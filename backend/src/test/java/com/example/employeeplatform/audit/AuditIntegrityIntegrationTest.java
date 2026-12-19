package com.example.employeeplatform.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.employeeplatform.support.OrgFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

/** Design doc 5.6, 5.8, 14, 15.7: audit and approval records are append-only. */
class AuditIntegrityIntegrationTest extends OrgFixture {

    @Test
    @DisplayName("Employee tries to modify audit history -> operation denied (API)")
    void employeeCannotModifyAuditViaApi() throws Exception {
        submitLeave(employeeA);
        mvc.perform(as(employeeA, get("/api/admin/audit-logs"))).andExpect(status().isForbidden());
        mvc.perform(as(employeeA, delete("/api/admin/audit-logs/1"))).andExpect(status().isForbidden());
        mvc.perform(as(employeeA, put("/api/admin/audit-logs/1")).content("{}")).andExpect(status().isForbidden());
        // Even an admin has no write endpoint for the audit trail.
        mvc.perform(as(admin, delete("/api/admin/audit-logs/1")))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isIn(404, 405));
        assertThat(jdbc.queryForObject("select count(*) from audit_logs", Long.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("Audit logs and approval history reject UPDATE and DELETE at the database level")
    void databaseTriggersBlockModification() throws Exception {
        long id = submitLeave(employeeA);
        approve(manager, id, "ok");

        assertThatThrownBy(() -> jdbc.update("update audit_logs set action = 'TAMPERED'"))
                .isInstanceOf(DataAccessException.class).hasStackTraceContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("delete from audit_logs"))
                .isInstanceOf(DataAccessException.class).hasStackTraceContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("update approval_history set decision = 'REJECTED'"))
                .isInstanceOf(DataAccessException.class).hasStackTraceContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("delete from approval_history"))
                .isInstanceOf(DataAccessException.class).hasStackTraceContaining("append-only");

        assertThat(jdbc.queryForObject("select decision from approval_history", String.class)).isEqualTo("APPROVED");
    }

    @Test
    @DisplayName("Database constraints: no self-approval, valid dates, one decision per request")
    void databaseConstraints() throws Exception {
        assertThatThrownBy(() -> jdbc.update("""
                insert into employee_requests (employee_id, request_type_id, assigned_approver_id, start_date, end_date)
                values (?, 1, ?, date '2027-01-01', date '2027-01-02')""", employeeA.getId(), employeeA.getId()))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("""
                insert into employee_requests (employee_id, request_type_id, assigned_approver_id, start_date, end_date)
                values (?, 1, ?, date '2027-01-05', date '2027-01-02')""", employeeA.getId(), manager.getId()))
                .isInstanceOf(DataAccessException.class);
        long id = submitLeave(employeeA);
        approve(manager, id, "ok");
        assertThatThrownBy(() -> jdbc.update(
                "insert into approval_history (request_id, approver_id, decision) values (?, ?, 'REJECTED')",
                id, manager.getId()))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    @DisplayName("Admin and HR can read the audit trail; metadata contains no private text")
    void readAuditTrail() throws Exception {
        long id = submitLeave(employeeA);
        approve(manager, id, "secret comment");
        for (var reader : java.util.List.of(admin, hr)) {
            String raw = mvc.perform(as(reader, get("/api/admin/audit-logs")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(2))
                    .andReturn().getResponse().getContentAsString();
            assertThat(raw).doesNotContain(SECRET_REASON).doesNotContain("secret comment");
        }
    }
}
