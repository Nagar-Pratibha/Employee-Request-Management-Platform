package com.example.employeeplatform.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.employeeplatform.notification.service.OutboxProcessor;
import com.example.employeeplatform.notification.service.ReminderService;
import com.example.employeeplatform.support.OrgFixture;
import com.example.employeeplatform.support.TestNotificationChannel;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Design doc 5.7, 5.9, 11, 14: notifications, outbox reliability and reminders. */
class NotificationIntegrationTest extends OrgFixture {

    @Autowired
    private OutboxProcessor outboxProcessor;

    @Autowired
    private ReminderService reminderService;

    @Test
    @DisplayName("Outbox events are delivered as in-app notifications and marked SENT")
    void deliversNotifications() throws Exception {
        long id = submitLeave(employeeA);
        assertThat(outboxProcessor.processBatch()).isEqualTo(1);

        mvc.perform(as(manager, get("/api/notifications")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].notificationType").value("NEW_REQUEST"))
                .andExpect(jsonPath("$.content[0].requestId").value(id))
                .andExpect(jsonPath("$.content[0].read").value(false));
        assertThat(jdbc.queryForObject("select delivery_status from notification_outbox", String.class))
                .isEqualTo("SENT");
        assertThat(TestNotificationChannel.sentCount()).isEqualTo(1);

        approve(manager, id, "fine");
        outboxProcessor.processBatch();
        mvc.perform(as(employeeA, get("/api/notifications")))
                .andExpect(jsonPath("$.content[0].notificationType").value("REQUEST_APPROVED"));
    }

    @Test
    @DisplayName("Notification messages never contain private reasons or comments")
    void messagesArePrivacySafe() throws Exception {
        long id = submitLeave(employeeA);
        approve(manager, id, "very private comment");
        outboxProcessor.processBatch();
        String payloads = jdbc.queryForObject("select string_agg(payload::text, ' ') from notification_outbox",
                String.class);
        String messages = jdbc.queryForObject("select string_agg(message, ' ') from notifications", String.class);
        assertThat(payloads + messages).doesNotContain(SECRET_REASON).doesNotContain("very private comment");
    }

    @Test
    @DisplayName("Notification delivery fails -> approval stays committed, outbox event remains available for retry")
    void deliveryFailureIsRetried() throws Exception {
        long id = submitLeave(employeeA);
        approve(manager, id, "ok");
        TestNotificationChannel.failDeliveries(true);

        assertThat(outboxProcessor.processBatch()).isZero();

        assertThat(jdbc.queryForObject("select status from employee_requests where id = ?", String.class, id))
                .isEqualTo("APPROVED");
        assertThat(jdbc.queryForList("select delivery_status from notification_outbox", String.class))
                .containsOnly("PENDING");
        assertThat(jdbc.queryForList("select retry_count from notification_outbox", Integer.class))
                .containsOnly(1);
        assertThat(jdbc.queryForObject("select count(*) from notifications", Long.class)).isZero();

        TestNotificationChannel.failDeliveries(false);
        assertThat(outboxProcessor.processBatch()).isEqualTo(2);
        assertThat(jdbc.queryForList("select delivery_status from notification_outbox", String.class))
                .containsOnly("SENT");
        assertThat(jdbc.queryForObject("select count(*) from notifications", Long.class)).isEqualTo(2);
    }

    @Test
    @DisplayName("Events are marked FAILED after the configured max retries")
    void exhaustedRetries() throws Exception {
        submitLeave(employeeA);
        TestNotificationChannel.failDeliveries(true);
        for (int i = 0; i < 5; i++) {
            outboxProcessor.processBatch();
        }
        Map<String, Object> row = jdbc.queryForMap("select delivery_status, retry_count, processed_at "
                + "from notification_outbox");
        assertThat(row.get("delivery_status")).isEqualTo("FAILED");
        assertThat(row.get("retry_count")).isEqualTo(3); // app.outbox.max-retries in test profile
        assertThat(row.get("processed_at")).isNotNull();
    }

    @Test
    @DisplayName("Users can mark only their own notifications as read")
    void markRead() throws Exception {
        submitLeave(employeeA);
        outboxProcessor.processBatch();
        JsonNode page = read(mvc.perform(as(manager, get("/api/notifications"))).andReturn());
        long notificationId = page.get("content").get(0).get("id").asLong();

        mvc.perform(as(employeeA2, patch("/api/notifications/{id}/read", notificationId)))
                .andExpect(status().isNotFound());
        mvc.perform(as(manager, patch("/api/notifications/{id}/read", notificationId)))
                .andExpect(status().isNoContent());
        mvc.perform(as(manager, get("/api/notifications/unread-count")))
                .andExpect(jsonPath("$.unread").value(0));
    }

    @Test
    @DisplayName("Overdue pending requests trigger a reminder, never an automatic approval")
    void reminders() throws Exception {
        long id = submitLeave(employeeA);
        jdbc.update("update employee_requests set submitted_at = now() - interval '3 days' where id = ?", id);

        assertThat(reminderService.enqueueReminders()).isEqualTo(1);
        assertThat(reminderService.enqueueReminders()).isZero(); // undelivered reminder already queued
        outboxProcessor.processBatch();
        assertThat(reminderService.enqueueReminders()).isZero(); // reminded within repeat interval

        assertThat(jdbc.queryForObject("select count(*) from notifications where notification_type = "
                + "'PENDING_REMINDER' and user_id = ?", Long.class, manager.getId())).isEqualTo(1);
        assertThat(jdbc.queryForObject("select status from employee_requests where id = ?", String.class, id))
                .isEqualTo("PENDING");
        assertThat(jdbc.queryForObject("select count(*) from approval_history", Long.class)).isZero();
    }

    @Test
    @DisplayName("Recent pending requests do not trigger reminders")
    void noEarlyReminder() throws Exception {
        submitLeave(employeeA);
        assertThat(reminderService.enqueueReminders()).isZero();
    }
}
