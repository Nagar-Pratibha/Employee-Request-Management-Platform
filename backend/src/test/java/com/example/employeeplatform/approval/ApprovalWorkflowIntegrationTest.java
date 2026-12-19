package com.example.employeeplatform.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.employeeplatform.approval.entity.Decision;
import com.example.employeeplatform.approval.service.ApprovalService;
import com.example.employeeplatform.common.Exceptions.ConflictException;
import com.example.employeeplatform.security.AuthenticatedEmployee;
import com.example.employeeplatform.support.OrgFixture;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Design doc section 14: approval scenarios. */
class ApprovalWorkflowIntegrationTest extends OrgFixture {

    @Autowired
    private ApprovalService approvalService;

    @Test
    @DisplayName("Assigned manager approves request -> success, approval history + audit + outbox in one tx")
    void assignedManagerApproves() throws Exception {
        long id = submitLeave(employeeA);

        mvc.perform(as(manager, post("/api/manager/requests/{id}/approve", id))
                        .content(body(Map.of("comments", "Enjoy your time off"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.decision.decision").value("APPROVED"))
                .andExpect(jsonPath("$.decision.decidedBy.id").value(manager.getId()))
                .andExpect(jsonPath("$.decision.comments").value("Enjoy your time off"))
                .andExpect(jsonPath("$.decision.decidedAt").exists())
                .andExpect(jsonPath("$.version").value(1));

        Map<String, Object> history = jdbc.queryForMap(
                "select approver_id, decision, comments from approval_history where request_id = ?", id);
        assertThat(history.get("approver_id")).isEqualTo(manager.getId());
        assertThat(history.get("decision")).isEqualTo("APPROVED");
        assertThat(jdbc.queryForObject(
                "select metadata::text from audit_logs where action = 'REQUEST_APPROVED'", String.class))
                .doesNotContain("Enjoy your time off");
        assertThat(jdbc.queryForObject(
                "select count(*) from notification_outbox where event_type = 'REQUEST_APPROVED'", Long.class))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Request is rejected -> rejection history created with private comments")
    void rejection() throws Exception {
        long id = submitLeave(employeeA);
        mvc.perform(as(manager, post("/api/manager/requests/{id}/reject", id))
                        .content(body(Map.of("comments", "Release week, please pick other dates"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.decision.decision").value("REJECTED"));
        assertThat(jdbc.queryForObject(
                "select decision from approval_history where request_id = ?", String.class, id))
                .isEqualTo("REJECTED");
        assertThat(jdbc.queryForObject(
                "select count(*) from audit_logs where action = 'REQUEST_REJECTED'", Long.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("Unassigned manager approves request -> forbidden")
    void unassignedManager() throws Exception {
        long id = submitLeave(employeeA);
        mvc.perform(as(otherManager, post("/api/manager/requests/{id}/approve", id)).content("{}"))
                .andExpect(status().isForbidden());
        // Higher-level managers are not approvers either (no delegation / multi-stage in MVP).
        mvc.perform(as(seniorManager, post("/api/manager/requests/{id}/approve", id)).content("{}"))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("select status from employee_requests where id = ?", String.class, id))
                .isEqualTo("PENDING");
    }

    @Test
    @DisplayName("Employee approves own request -> forbidden")
    void selfApproval() throws Exception {
        long employeeRequest = submitLeave(employeeA);
        // Plain employees have no access to manager endpoints at all.
        mvc.perform(as(employeeA, post("/api/manager/requests/{id}/approve", employeeRequest)).content("{}"))
                .andExpect(status().isForbidden());

        // A manager cannot approve their own request either.
        long managerRequest = submitLeave(manager);
        mvc.perform(as(manager, post("/api/manager/requests/{id}/approve", managerRequest)).content("{}"))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("select count(*) from approval_history", Long.class)).isZero();
    }

    @Test
    @DisplayName("A request receives only one final decision; it cannot be overwritten")
    void singleDecision() throws Exception {
        long id = submitLeave(employeeA);
        approve(manager, id, "first");
        mvc.perform(as(manager, post("/api/manager/requests/{id}/reject", id)).content("{}"))
                .andExpect(status().isConflict());
        mvc.perform(as(manager, post("/api/manager/requests/{id}/approve", id)).content("{}"))
                .andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("select count(*) from approval_history where request_id = ?",
                Long.class, id)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select status from employee_requests where id = ?", String.class, id))
                .isEqualTo("APPROVED");
    }

    @Test
    @DisplayName("Cancelled request cannot be approved")
    void cancelledCannotBeApproved() throws Exception {
        long id = submitLeave(employeeA);
        mvc.perform(as(employeeA, org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch("/api/requests/{id}/cancel", id)))
                .andExpect(status().isOk());
        mvc.perform(as(manager, post("/api/manager/requests/{id}/approve", id)).content("{}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Two approval attempts happen simultaneously -> only one succeeds")
    void concurrentDecisions() throws Exception {
        long id = submitLeave(employeeA);
        AuthenticatedEmployee approver = principal(manager);
        int attempts = 6;
        ExecutorService pool = Executors.newFixedThreadPool(attempts);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < attempts; i++) {
            Decision decision = i % 2 == 0 ? Decision.APPROVED : Decision.REJECTED;
            Callable<Boolean> task = () -> {
                start.await();
                try {
                    approvalService.decide(approver, id, decision, "attempt");
                    return true;
                } catch (ConflictException | org.springframework.dao.DataIntegrityViolationException e) {
                    return false;
                }
            };
            results.add(pool.submit(task));
        }
        start.countDown();
        int successes = 0;
        for (Future<Boolean> f : results) {
            if (f.get(30, TimeUnit.SECONDS)) {
                successes++;
            }
        }
        pool.shutdown();

        assertThat(successes).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from approval_history where request_id = ?",
                Long.class, id)).isEqualTo(1);
        String finalStatus = jdbc.queryForObject("select status from employee_requests where id = ?",
                String.class, id);
        String recorded = jdbc.queryForObject("select decision from approval_history where request_id = ?",
                String.class, id);
        assertThat(finalStatus).isEqualTo(recorded);
        assertThat(jdbc.queryForObject("select count(*) from audit_logs where action in "
                + "('REQUEST_APPROVED','REQUEST_REJECTED')", Long.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("Manager dashboard lists only requests assigned to the manager")
    void managerDashboard() throws Exception {
        submitLeave(employeeA);
        submit(employeeA2, "WFH", START, START);
        submitLeave(otherManager); // assigned to director, not to manager B

        mvc.perform(as(manager, get("/api/manager/requests/pending")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].permissions.canDecide").value(true));
        mvc.perform(as(director, get("/api/manager/requests/pending")))
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(as(employeeA, get("/api/manager/requests")))
                .andExpect(status().isForbidden());
    }
}
