package com.example.employeeplatform.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.employeeplatform.notification.entity.DeliveryStatus;
import com.example.employeeplatform.notification.entity.NotificationOutbox;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NotificationOutboxTest {

    private final Instant now = Instant.parse("2027-01-01T00:00:00Z");

    @Test
    void failedAttemptsReturnToPendingUntilLimit() {
        NotificationOutbox event = new NotificationOutbox("NEW_REQUEST", Map.of(), now);
        event.markAttemptFailed(3, now);
        assertThat(event.getDeliveryStatus()).isEqualTo(DeliveryStatus.PENDING);
        assertThat(event.getRetryCount()).isEqualTo(1);
        event.markAttemptFailed(3, now);
        event.markAttemptFailed(3, now);
        assertThat(event.getDeliveryStatus()).isEqualTo(DeliveryStatus.FAILED);
        assertThat(event.getProcessedAt()).isEqualTo(now);
    }

    @Test
    void markSentSetsProcessedAt() {
        NotificationOutbox event = new NotificationOutbox("NEW_REQUEST", Map.of(), now);
        event.markSent(now);
        assertThat(event.getDeliveryStatus()).isEqualTo(DeliveryStatus.SENT);
        assertThat(event.getProcessedAt()).isEqualTo(now);
    }
}
