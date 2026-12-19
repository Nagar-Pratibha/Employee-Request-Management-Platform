package com.example.employeeplatform.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.employeeplatform.employee.entity.Employee;
import com.example.employeeplatform.support.OrgFixture;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Design doc section 14: submission and editing scenarios. */
class RequestWorkflowIntegrationTest extends OrgFixture {

    @Test
    @DisplayName("Employee submits Leave request -> created as PENDING, approver = reporting manager")
    void submitLeave() throws Exception {
        mvc.perform(as(employeeA, post("/api/requests"))
                        .content(body(createBody("LEAVE", START, END, SECRET_REASON))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.requestType.code").value("LEAVE"))
                .andExpect(jsonPath("$.employee.id").value(employeeA.getId()))
                .andExpect(jsonPath("$.assignedApprover.id").value(manager.getId()))
                .andExpect(jsonPath("$.reason").value(SECRET_REASON))
                .andExpect(jsonPath("$.version").value(0));

        assertThat(jdbc.queryForObject(
                "select count(*) from audit_logs where action = 'REQUEST_CREATED'", Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "select count(*) from notification_outbox where event_type = 'NEW_REQUEST'", Long.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("Employee submits WFH request -> created as PENDING")
    void submitWfh() throws Exception {
        mvc.perform(as(employeeA, post("/api/requests"))
                        .content(body(createBody("WFH", START, START, null))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.requestType.code").value("WFH"));
    }

    @Test
    @DisplayName("Employee has no manager -> submission rejected with clear validation error")
    void noManager() throws Exception {
        Employee orphan = employee("O001", "Orphan O", null);
        mvc.perform(as(orphan, post("/api/requests"))
                        .content(body(createBody("LEAVE", START, END, null))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail", containsString("reporting manager")));
        assertThat(jdbc.queryForObject("select count(*) from employee_requests", Long.class)).isZero();
    }

    @Test
    @DisplayName("Manager submits own request -> assigned to their own manager")
    void managerSubmitsOwn() throws Exception {
        mvc.perform(as(manager, post("/api/requests"))
                        .content(body(createBody("LEAVE", START, END, null))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assignedApprover.id").value(seniorManager.getId()));
    }

    @Test
    @DisplayName("Invalid date range and missing fields are rejected")
    void validation() throws Exception {
        mvc.perform(as(employeeA, post("/api/requests"))
                        .content(body(createBody("LEAVE", END, START, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("End date")));
        mvc.perform(as(employeeA, post("/api/requests")).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Overlapping pending/approved requests are rejected")
    void overlap() throws Exception {
        submitLeave(employeeA);
        mvc.perform(as(employeeA, post("/api/requests"))
                        .content(body(createBody("WFH", END, END.plusDays(1), null))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail", containsString("overlap")));
    }

    @Test
    @DisplayName("Employee edits own pending request -> update successful, version incremented, audited")
    void editOwnPending() throws Exception {
        long id = submitLeave(employeeA);
        Map<String, Object> update = updateBody("WFH", 0);

        mvc.perform(as(employeeA, put("/api/requests/{id}", id)).content(body(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestType.code").value("WFH"))
                .andExpect(jsonPath("$.endDate").value(END.plusDays(1).toString()))
                .andExpect(jsonPath("$.reason").value("Updated reason"))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.assignedApprover.id").value(manager.getId()));

        String metadata = jdbc.queryForObject(
                "select metadata::text from audit_logs where action = 'REQUEST_UPDATED'", String.class);
        assertThat(metadata).contains("changedFields").contains("reason");
        assertThat(metadata).doesNotContain("Updated reason").doesNotContain(SECRET_REASON);
    }

    @Test
    @DisplayName("Stale version on edit -> 409 conflict (optimistic locking)")
    void staleVersion() throws Exception {
        long id = submitLeave(employeeA);
        mvc.perform(as(employeeA, put("/api/requests/{id}", id)).content(body(updateBody("WFH", 0))))
                .andExpect(status().isOk());
        mvc.perform(as(employeeA, put("/api/requests/{id}", id)).content(body(updateBody("LEAVE", 0))))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Employee edits approved request -> rejected (read-only)")
    void editApproved() throws Exception {
        long id = submitLeave(employeeA);
        approve(manager, id, "ok");
        mvc.perform(as(employeeA, put("/api/requests/{id}", id)).content(body(updateBody("WFH", 1))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("read-only")));
    }

    @Test
    @DisplayName("Employee edits another employee's request -> forbidden")
    void editOthers() throws Exception {
        long id = submitLeave(employeeA);
        mvc.perform(as(employeeA2, put("/api/requests/{id}", id)).content(body(updateBody("WFH", 0))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Employee changes assigned approver / owner / status -> rejected, record unchanged")
    void changeProtectedFields() throws Exception {
        long id = submitLeave(employeeA);
        for (String field : new String[] {"assignedApproverId", "employeeId", "status", "submittedAt"}) {
            Map<String, Object> update = updateBody("LEAVE", 0);
            update.put(field, field.equals("status") ? "APPROVED"
                    : field.equals("submittedAt") ? "2020-01-01T00:00:00Z" : otherManager.getId());
            mvc.perform(as(employeeA, put("/api/requests/{id}", id)).content(body(update)))
                    .andExpect(status().isBadRequest());
        }
        Map<String, Object> row = jdbc.queryForMap(
                "select assigned_approver_id, employee_id, status from employee_requests where id = ?", id);
        assertThat(row.get("assigned_approver_id")).isEqualTo(manager.getId());
        assertThat(row.get("employee_id")).isEqualTo(employeeA.getId());
        assertThat(row.get("status")).isEqualTo("PENDING");
    }

    @Test
    @DisplayName("Employee cancels own pending request -> CANCELLED, read-only, audited, approver notified")
    void cancel() throws Exception {
        long id = submitLeave(employeeA);
        mvc.perform(as(employeeA, patch("/api/requests/{id}/cancel", id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.permissions.canEdit").value(false));

        mvc.perform(as(employeeA, patch("/api/requests/{id}/cancel", id)))
                .andExpect(status().isConflict());
        mvc.perform(as(employeeA, put("/api/requests/{id}", id)).content(body(updateBody("WFH", 1))))
                .andExpect(status().isConflict());
        assertThat(jdbc.queryForObject(
                "select count(*) from audit_logs where action = 'REQUEST_CANCELLED'", Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "select count(*) from notification_outbox where event_type = 'REQUEST_CANCELLED'", Long.class))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Another employee cannot cancel someone else's request")
    void cancelOthers() throws Exception {
        long id = submitLeave(employeeA);
        mvc.perform(as(employeeA2, patch("/api/requests/{id}/cancel", id)))
                .andExpect(status().isForbidden());
        mvc.perform(as(manager, patch("/api/requests/{id}/cancel", id)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("My requests lists only the caller's own requests")
    void myRequests() throws Exception {
        submitLeave(employeeA);
        submit(employeeA2, "WFH", START, START);
        JsonNode page = read(mvc.perform(as(employeeA, get("/api/requests/my")))
                .andExpect(status().isOk()).andReturn());
        assertThat(page.get("totalElements").asInt()).isEqualTo(1);
        assertThat(page.get("content").get(0).get("employee").get("id").asLong()).isEqualTo(employeeA.getId());
    }

    @Test
    @DisplayName("Manager changes after submission -> existing assigned approver remains unchanged")
    void managerChangeKeepsApprover() throws Exception {
        long oldRequest = submitLeave(employeeA);

        mvc.perform(as(admin, put("/api/admin/employees/{id}/manager", employeeA.getId()))
                        .content(body(Map.of("managerId", otherManager.getId()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.manager.id").value(otherManager.getId()));

        mvc.perform(as(employeeA, get("/api/requests/{id}", oldRequest)))
                .andExpect(jsonPath("$.assignedApprover.id").value(manager.getId()));

        // The original approver can still decide it; the new manager cannot.
        mvc.perform(as(otherManager, post("/api/manager/requests/{id}/approve", oldRequest)).content("{}"))
                .andExpect(status().isForbidden());
        approve(manager, oldRequest, "approved by original approver");

        // New requests use the updated reporting line.
        long newRequest = submit(employeeA, "WFH", END.plusDays(5), END.plusDays(5));
        mvc.perform(as(employeeA, get("/api/requests/{id}", newRequest)))
                .andExpect(jsonPath("$.assignedApprover.id").value(otherManager.getId()));

        assertThat(jdbc.queryForObject(
                "select count(*) from audit_logs where action = 'EMPLOYEE_MANAGER_CHANGED'", Long.class))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Request types endpoint lists LEAVE and WFH")
    void requestTypes() throws Exception {
        mvc.perform(as(employeeA, get("/api/request-types")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("LEAVE"))
                .andExpect(jsonPath("$[1].code").value("WFH"));
    }

    private Map<String, Object> updateBody(String type, long version) {
        Map<String, Object> body = new LinkedHashMap<>(createBody(type, START, END.plusDays(1), "Updated reason"));
        body.put("version", version);
        return body;
    }
}
