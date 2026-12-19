package com.example.employeeplatform.notification.service;

import com.example.employeeplatform.employee.entity.Employee;
import com.example.employeeplatform.employee.repository.EmployeeRepository;
import com.example.employeeplatform.notification.entity.Notification;
import com.example.employeeplatform.notification.entity.NotificationOutbox;
import com.example.employeeplatform.notification.entity.NotificationType;
import com.example.employeeplatform.notification.repository.NotificationRepository;
import com.example.employeeplatform.request.entity.EmployeeRequest;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Turns one outbox event into in-app notifications plus optional external channel sends. */
@Service
public class NotificationDeliveryService {

    private final NotificationRepository notificationRepository;
    private final EmployeeRepository employeeRepository;
    private final EntityManager entityManager;
    private final List<NotificationChannel> channels;
    private final Clock clock;

    public NotificationDeliveryService(NotificationRepository notificationRepository,
                                       EmployeeRepository employeeRepository,
                                       EntityManager entityManager,
                                       List<NotificationChannel> channels,
                                       Clock clock) {
        this.notificationRepository = notificationRepository;
        this.employeeRepository = employeeRepository;
        this.entityManager = entityManager;
        this.channels = channels;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void deliver(NotificationOutbox event) {
        var payload = event.getPayload();
        NotificationType type = NotificationType.valueOf(
                String.valueOf(payload.get(OutboxService.KEY_TYPE)));
        Long requestId = toLong(payload.get(OutboxService.KEY_REQUEST_ID));
        String message = String.valueOf(payload.get(OutboxService.KEY_MESSAGE));
        List<?> recipients = (List<?>) payload.get(OutboxService.KEY_RECIPIENTS);

        EmployeeRequest requestRef = requestId == null
                ? null : entityManager.getReference(EmployeeRequest.class, requestId);
        Instant now = Instant.now(clock);

        for (Object rawRecipient : recipients) {
            Long recipientId = toLong(rawRecipient);
            Employee recipient = employeeRepository.findById(recipientId).orElse(null);
            if (recipient == null || !recipient.isActive()) {
                continue;
            }
            notificationRepository.save(new Notification(recipient, requestRef, message, type, now));
            for (NotificationChannel channel : channels) {
                channel.send(recipient, type, requestId, message);
            }
        }
    }

    private static Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number n) {
            return n.longValue();
        }
        return Long.valueOf(value.toString());
    }
}
