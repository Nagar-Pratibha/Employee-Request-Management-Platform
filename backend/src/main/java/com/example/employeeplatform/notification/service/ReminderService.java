package com.example.employeeplatform.notification.service;

import com.example.employeeplatform.config.AppProperties;
import com.example.employeeplatform.notification.entity.NotificationType;
import com.example.employeeplatform.notification.repository.NotificationOutboxRepository;
import com.example.employeeplatform.notification.repository.NotificationRepository;
import com.example.employeeplatform.request.entity.EmployeeRequest;
import com.example.employeeplatform.request.repository.EmployeeRequestRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sends PENDING_REMINDER notifications to approvers of requests that have waited longer than
 * the configured threshold. Reminders never change request status: there is no automatic
 * approval due to manager inactivity (design doc 2.6, 11).
 */
@Service
public class ReminderService {

    private final EmployeeRequestRepository requestRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationOutboxRepository outboxRepository;
    private final OutboxService outboxService;
    private final AppProperties properties;
    private final Clock clock;

    public ReminderService(EmployeeRequestRepository requestRepository,
                           NotificationRepository notificationRepository,
                           NotificationOutboxRepository outboxRepository,
                           OutboxService outboxService,
                           AppProperties properties,
                           Clock clock) {
        this.requestRepository = requestRepository;
        this.notificationRepository = notificationRepository;
        this.outboxRepository = outboxRepository;
        this.outboxService = outboxService;
        this.properties = properties;
        this.clock = clock;
    }

    /** @return number of reminders enqueued */
    @Transactional
    public int enqueueReminders() {
        Instant now = Instant.now(clock);
        Instant submittedBefore = now.minus(properties.reminder().pendingAfter());
        Instant lastReminderAfter = now.minus(properties.reminder().repeatInterval());

        List<EmployeeRequest> overdue = requestRepository.findPendingSubmittedBefore(submittedBefore);
        int count = 0;
        for (EmployeeRequest r : overdue) {
            boolean recentlyReminded = notificationRepository.existsByRequestIdAndNotificationTypeAndCreatedAtAfter(
                    r.getId(), NotificationType.PENDING_REMINDER, lastReminderAfter);
            if (recentlyReminded || outboxRepository.existsUndeliveredReminder(r.getId())) {
                continue;
            }
            String message = "Reminder: %s's %s request (%s to %s) is awaiting your decision."
                    .formatted(r.getEmployee().getName(), r.getRequestType().getName(),
                            r.getStartDate(), r.getEndDate());
            outboxService.enqueue(NotificationType.PENDING_REMINDER, r.getId(),
                    List.of(r.getAssignedApprover().getId()), message);
            count++;
        }
        return count;
    }
}
