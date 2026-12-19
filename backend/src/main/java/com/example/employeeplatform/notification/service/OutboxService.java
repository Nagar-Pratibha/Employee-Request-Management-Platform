package com.example.employeeplatform.notification.service;

import com.example.employeeplatform.notification.entity.NotificationOutbox;
import com.example.employeeplatform.notification.entity.NotificationType;
import com.example.employeeplatform.notification.repository.NotificationOutboxRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Enqueues notification events in the caller's transaction (transactional outbox).
 * If the business transaction rolls back, the event disappears with it; if it commits,
 * the event is guaranteed to be persisted for delivery.
 */
@Service
public class OutboxService {

    public static final String KEY_TYPE = "notificationType";
    public static final String KEY_REQUEST_ID = "requestId";
    public static final String KEY_RECIPIENTS = "recipientIds";
    public static final String KEY_MESSAGE = "message";

    private final NotificationOutboxRepository repository;
    private final Clock clock;

    public OutboxService(NotificationOutboxRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** @param message must not contain private request data (reason, comments). */
    @Transactional(propagation = Propagation.MANDATORY)
    public NotificationOutbox enqueue(NotificationType type, Long requestId, List<Long> recipientIds,
                                      String message) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put(KEY_TYPE, type.name());
        payload.put(KEY_REQUEST_ID, requestId);
        payload.put(KEY_RECIPIENTS, List.copyOf(recipientIds));
        payload.put(KEY_MESSAGE, message);
        return repository.save(new NotificationOutbox(type.name(), payload, Instant.now(clock)));
    }
}
