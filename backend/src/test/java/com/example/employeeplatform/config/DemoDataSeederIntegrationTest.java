package com.example.employeeplatform.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.employeeplatform.employee.entity.Employee;
import com.example.employeeplatform.support.IntegrationTestBase;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

/** The demo dataset must be internally consistent and usable for logging in. */
@ActiveProfiles({"test", "demo"})
@TestPropertySource(properties = "app.demo.password=" + DemoDataSeederIntegrationTest.DEMO_PASSWORD)
class DemoDataSeederIntegrationTest extends IntegrationTestBase {

    static final String DEMO_PASSWORD = "Demo-Test@123";

    @Autowired
    private DemoDataSeeder seeder;

    @BeforeEach
    void seed() {
        seeder.run(null); // the base class truncated the tables, so the seeder runs again
    }

    @Test
    @DisplayName("Seeds employees and requests in every status")
    void counts() {
        assertThat(jdbc.queryForObject("select count(*) from employees", Long.class)).isEqualTo(21);
        Map<String, Long> byStatus = new java.util.HashMap<>();
        jdbc.query("select status, count(*) c from employee_requests group by status",
                rs -> { byStatus.put(rs.getString(1), rs.getLong(2)); });
        assertThat(byStatus).containsOnlyKeys("PENDING", "APPROVED", "REJECTED", "CANCELLED");
        assertThat(byStatus.values().stream().mapToLong(Long::longValue).sum()).isEqualTo(28);
    }

    @Test
    @DisplayName("Data is consistent with the business rules")
    void consistency() {
        // Every decided request has exactly one matching approval record by its assigned approver.
        assertThat(jdbc.queryForObject("""
                select count(*) from employee_requests r
                left join approval_history h on h.request_id = r.id
                where r.status in ('APPROVED','REJECTED')
                  and (h.id is null or h.decision <> r.status or h.approver_id <> r.assigned_approver_id)
                """, Long.class)).isZero();
        assertThat(jdbc.queryForObject("""
                select count(*) from approval_history h join employee_requests r on r.id = h.request_id
                where r.status not in ('APPROVED','REJECTED')""", Long.class)).isZero();
        // Every request has a creation audit entry; decisions are never before submission.
        assertThat(jdbc.queryForObject("""
                select count(*) from employee_requests r where not exists (
                  select 1 from audit_logs a where a.entity_type = 'EMPLOYEE_REQUEST'
                    and a.entity_id = r.id and a.action = 'REQUEST_CREATED')""", Long.class)).isZero();
        assertThat(jdbc.queryForObject("""
                select count(*) from approval_history h join employee_requests r on r.id = h.request_id
                where h.decided_at < r.submitted_at""", Long.class)).isZero();
        // No timestamps in the future.
        assertThat(jdbc.queryForObject(
                "select count(*) from employee_requests where submitted_at > now() or updated_at > now()",
                Long.class)).isZero();
        // No overlapping active requests for the same employee.
        assertThat(jdbc.queryForObject("""
                select count(*) from employee_requests a join employee_requests b
                  on a.employee_id = b.employee_id and a.id < b.id
                 and a.status in ('PENDING','APPROVED') and b.status in ('PENDING','APPROVED')
                 and a.start_date <= b.end_date and b.start_date <= a.end_date""", Long.class)).isZero();
        // Audit metadata never contains private reasons.
        assertThat(jdbc.queryForObject("""
                select count(*) from audit_logs a join employee_requests r
                  on a.entity_type = 'EMPLOYEE_REQUEST' and a.entity_id = r.id
                where r.reason is not null and a.metadata::text like '%' || r.reason || '%'""", Long.class))
                .isZero();
    }

    @Test
    @DisplayName("Re-org case: Chen's old request keeps the original approver")
    void approverFrozenAfterReorg() {
        Long omar = id("EMP011");
        Long mia = id("EMP003");
        Long chen = id("EMP010");
        assertThat(jdbc.queryForObject("select manager_id from employees where id = ?", Long.class, chen))
                .isEqualTo(mia);
        List<Long> approvers = jdbc.queryForList(
                "select assigned_approver_id from employee_requests where employee_id = ? order by start_date",
                Long.class, chen);
        assertThat(approvers).containsExactly(omar, mia);
    }

    @Test
    @DisplayName("Demo accounts can log in, including the admin; inactive account cannot")
    void logins() throws Exception {
        for (String email : List.of("adam.admin@example.com", "alice.employee@example.com",
                "mia.manager@example.com", "hana.hr@example.com", "victor.newman@example.com")) {
            mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                            .content(body(Map.of("email", email, "password", DEMO_PASSWORD))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.email").value(email));
        }
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", "tom.former@example.com",
                                "password", DEMO_PASSWORD))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Seeded data drives the dashboards")
    void dashboards() throws Exception {
        Employee mia = employeeRepository.findById(id("EMP003")).orElseThrow();
        mvc.perform(as(mia, get("/api/manager/requests/pending")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4)); // Alice, Rahul, Bob and Chen (after the re-org)
        Employee adam = employeeRepository.findById(id("EMP007")).orElseThrow();
        mvc.perform(as(adam, get("/api/admin/employees")))
                .andExpect(jsonPath("$.totalElements").value(21));
        // Victor has no manager: submitting is rejected with a clear message.
        Employee victor = employeeRepository.findById(id("EMP020")).orElseThrow();
        mvc.perform(as(victor, post("/api/requests")).content(body(Map.of(
                        "requestTypeId", typeId("WFH"), "startDate", "2030-01-01", "endDate", "2030-01-01"))))
                .andExpect(status().isUnprocessableEntity());
    }

    private Long id(String code) {
        return jdbc.queryForObject("select id from employees where employee_code = ?", Long.class, code);
    }
}
