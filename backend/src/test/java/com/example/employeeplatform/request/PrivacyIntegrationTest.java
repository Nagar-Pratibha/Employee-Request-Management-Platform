package com.example.employeeplatform.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.employeeplatform.support.OrgFixture;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Design doc 2.4 / 9 / 14: public vs private request information. */
class PrivacyIntegrationTest extends OrgFixture {

    private static final String SECRET_COMMENT = "Private manager note";

    @Test
    @DisplayName("Other employee views public request -> private reason is not returned")
    void publicViewHasNoPrivateFields() throws Exception {
        long id = submitLeave(employeeA);
        approve(manager, id, SECRET_COMMENT);

        String raw = mvc.perform(as(employeeA2, get("/api/requests/public")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].employeeName").value("Employee A"))
                .andExpect(jsonPath("$.content[0].requestType").value("LEAVE"))
                .andExpect(jsonPath("$.content[0].startDate").value(START.toString()))
                .andExpect(jsonPath("$.content[0].endDate").value(END.toString()))
                .andExpect(jsonPath("$.content[0].status").value("APPROVED"))
                .andReturn().getResponse().getContentAsString();

        JsonNode item = json.readTree(raw).get("content").get(0);
        List<String> fields = new ArrayList<>();
        item.fieldNames().forEachRemaining(fields::add);
        assertThat(fields).containsExactlyInAnyOrder(
                "employeeName", "requestType", "requestTypeName", "startDate", "endDate", "status");
        // The private values must never reach the client, not even hidden.
        assertThat(raw).doesNotContain(SECRET_REASON).doesNotContain(SECRET_COMMENT);
    }

    @Test
    @DisplayName("Public view is identical for privileged users (private data never in public DTO)")
    void publicViewSameForApprover() throws Exception {
        submitLeave(employeeA);
        String raw = mvc.perform(as(manager, get("/api/requests/public")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(raw).doesNotContain(SECRET_REASON);
    }

    @Test
    @DisplayName("Public view supports filters")
    void publicFilters() throws Exception {
        submitLeave(employeeA);
        submit(employeeA2, "WFH", START.plusDays(30), START.plusDays(30));
        mvc.perform(as(employeeA, get("/api/requests/public").param("type", "WFH")))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].employeeName").value("Employee A2"));
        mvc.perform(as(employeeA, get("/api/requests/public")
                        .param("from", START.toString()).param("to", END.toString())))
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(as(employeeA, get("/api/requests/public").param("employee", "a2")))
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(as(employeeA, get("/api/requests/public").param("status", "APPROVED")))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @DisplayName("Other employee cannot read private details or history")
    void otherEmployeeDenied() throws Exception {
        long id = submitLeave(employeeA);
        mvc.perform(as(employeeA2, get("/api/requests/{id}", id))).andExpect(status().isForbidden());
        mvc.perform(as(employeeA2, get("/api/requests/{id}/history", id))).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Unauthorized user reads manager comments -> access denied (incl. other managers, admin)")
    void unauthorizedCommentsDenied() throws Exception {
        long id = submitLeave(employeeA);
        approve(manager, id, SECRET_COMMENT);
        for (var outsider : List.of(employeeA2, otherManager, seniorManager, admin)) {
            String raw = mvc.perform(as(outsider, get("/api/requests/{id}", id)))
                    .andExpect(status().isForbidden())
                    .andReturn().getResponse().getContentAsString();
            assertThat(raw).doesNotContain(SECRET_COMMENT).doesNotContain(SECRET_REASON);
        }
    }

    @Test
    @DisplayName("Owner, assigned approver and HR can read private details and comments")
    void authorizedViewers() throws Exception {
        long id = submitLeave(employeeA);
        approve(manager, id, SECRET_COMMENT);
        for (var viewer : List.of(employeeA, manager, hr)) {
            mvc.perform(as(viewer, get("/api/requests/{id}", id)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.reason").value(SECRET_REASON))
                    .andExpect(jsonPath("$.decision.comments").value(SECRET_COMMENT));
        }
        mvc.perform(as(employeeA, get("/api/requests/{id}/history", id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].action").value("REQUEST_CREATED"))
                .andExpect(jsonPath("$[1].action").value("REQUEST_APPROVED"));
    }

    @Test
    @DisplayName("Missing request -> 404")
    void notFound() throws Exception {
        mvc.perform(as(employeeA, get("/api/requests/{id}", 999_999))).andExpect(status().isNotFound());
    }
}
