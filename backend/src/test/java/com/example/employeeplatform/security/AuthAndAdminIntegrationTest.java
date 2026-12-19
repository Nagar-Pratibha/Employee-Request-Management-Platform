package com.example.employeeplatform.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.employeeplatform.support.OrgFixture;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** Authentication, CSRF, RBAC and hierarchy administration. */
class AuthAndAdminIntegrationTest extends OrgFixture {

    @Test
    @DisplayName("Unauthenticated requests receive 401")
    void unauthenticated() throws Exception {
        mvc.perform(get("/api/requests/public")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Wrong password -> 401 with generic message")
    void badCredentials() throws Exception {
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", employeeA.getEmail(), "password", "wrong-password"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password."));
    }

    @Test
    @DisplayName("State-changing requests without CSRF token are rejected")
    void csrfRequired() throws Exception {
        mvc.perform(post("/api/requests").with(user(principal(employeeA)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(createBody("LEAVE", START, END, null))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Team endpoint returns manager, peers and direct reports")
    void team() throws Exception {
        mvc.perform(as(employeeA, get("/api/employees/team")))
                .andExpect(jsonPath("$.manager.id").value(manager.getId()))
                .andExpect(jsonPath("$.peers[0].id").value(employeeA2.getId()))
                .andExpect(jsonPath("$.directReports").isEmpty());
        mvc.perform(as(manager, get("/api/employees/team")))
                .andExpect(jsonPath("$.directReports.length()").value(2));
    }

    @Test
    @DisplayName("Circular reporting relationships are prevented")
    void circularHierarchy() throws Exception {
        // Director D -> C -> B: making D report to B would close the loop.
        mvc.perform(as(admin, put("/api/admin/employees/{id}/manager", director.getId()))
                        .content(body(Map.of("managerId", manager.getId()))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail", containsString("circular")));
        mvc.perform(as(admin, put("/api/admin/employees/{id}/manager", manager.getId()))
                        .content(body(Map.of("managerId", manager.getId()))))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @DisplayName("Manager must hold the MANAGER role")
    void managerRoleRequired() throws Exception {
        mvc.perform(as(admin, put("/api/admin/employees/{id}/manager", employeeA.getId()))
                        .content(body(Map.of("managerId", employeeA2.getId()))))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @DisplayName("Only ADMIN can manage employees")
    void adminOnly() throws Exception {
        for (var nonAdmin : List.of(employeeA, manager, hr)) {
            mvc.perform(as(nonAdmin, get("/api/admin/employees"))).andExpect(status().isForbidden());
        }
        mvc.perform(as(admin, get("/api/admin/employees")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(8));
    }

    @Test
    @DisplayName("Admin creates an employee who can then log in and submit")
    void createEmployee() throws Exception {
        Map<String, Object> body = Map.of(
                "employeeCode", "N001", "name", "New Hire", "email", "new.hire@example.com",
                "password", "Welcome@123", "managerId", manager.getId(), "roles", List.of("EMPLOYEE"));
        mvc.perform(as(admin, post("/api/admin/employees")).content(body(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.manager.id").value(manager.getId()));
        mvc.perform(as(admin, post("/api/admin/employees")).content(body(body)))
                .andExpect(status().isConflict());

        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", "new.hire@example.com", "password", "Welcome@123"))))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select count(*) from audit_logs where action = 'EMPLOYEE_CREATED'",
                Long.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("Deactivated employee loses access immediately")
    void deactivation() throws Exception {
        mvc.perform(as(admin, put("/api/admin/employees/{id}/status", employeeA.getId()))
                        .content(body(Map.of("active", false))))
                .andExpect(status().isOk());
        mvc.perform(as(employeeA, get("/api/requests/my"))).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", employeeA.getEmail(), "password", PASSWORD))))
                .andExpect(status().isUnauthorized());
    }
}
