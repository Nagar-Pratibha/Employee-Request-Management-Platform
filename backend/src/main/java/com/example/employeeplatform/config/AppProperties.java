package com.example.employeeplatform.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Application-specific configuration bound from the {@code app.*} namespace. */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @DefaultValue Access access,
        @DefaultValue Outbox outbox,
        @DefaultValue Reminder reminder,
        @DefaultValue Security security) {

    /**
     * @param privateDetailRoles roles explicitly authorized by company policy to read private
     *                           request details (reason, manager comments, history). The request
     *                           owner and assigned approver always have access. ADMIN has no
     *                           default access (design doc section 9).
     */
    public record Access(@DefaultValue("HR") List<String> privateDetailRoles) {
    }

    /**
     * @param enabled    whether the background outbox worker runs
     * @param batchSize  max events processed per run
     * @param maxRetries failed delivery attempts before an event is marked FAILED
     */
    public record Outbox(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("50") int batchSize,
            @DefaultValue("5") int maxRetries) {
    }

    /**
     * @param enabled        whether pending-request reminders are generated
     * @param pendingAfter   minimum age of a PENDING request before its approver is reminded
     * @param repeatInterval minimum time between two reminders for the same request
     */
    public record Reminder(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("48h") Duration pendingAfter,
            @DefaultValue("24h") Duration repeatInterval) {
    }

    /** @param secureCookies mark the session cookie Secure (enable when served over HTTPS) */
    public record Security(@DefaultValue("false") boolean secureCookies) {
    }
}
