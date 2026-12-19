package com.example.employeeplatform.notification.scheduler;

import com.example.employeeplatform.notification.service.OutboxProcessor;
import com.example.employeeplatform.notification.service.ReminderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Background jobs. Each can be switched off independently via configuration. */
@Configuration
public class NotificationSchedulers {

    private static final Logger log = LoggerFactory.getLogger(NotificationSchedulers.class);

    @Component
    @ConditionalOnProperty(name = "app.outbox.enabled", havingValue = "true", matchIfMissing = true)
    static class OutboxScheduler {

        private final OutboxProcessor processor;

        OutboxScheduler(OutboxProcessor processor) {
            this.processor = processor;
        }

        @EventListener(ApplicationReadyEvent.class)
        void recoverOnStartup() {
            int reset = processor.recoverStuckEvents();
            if (reset > 0) {
                log.info("Recovered {} outbox events left in PROCESSING", reset);
            }
        }

        @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:5000}",
                initialDelayString = "${app.outbox.poll-interval-ms:5000}")
        void run() {
            try {
                int sent = processor.processBatch();
                if (sent > 0) {
                    log.debug("Delivered {} outbox events", sent);
                }
            } catch (RuntimeException ex) {
                log.error("Outbox processing run failed", ex);
            }
        }
    }

    @Component
    @ConditionalOnProperty(name = "app.reminder.enabled", havingValue = "true", matchIfMissing = true)
    static class ReminderScheduler {

        private final ReminderService reminderService;

        ReminderScheduler(ReminderService reminderService) {
            this.reminderService = reminderService;
        }

        @Scheduled(fixedDelayString = "${app.reminder.check-interval-ms:3600000}",
                initialDelayString = "${app.reminder.initial-delay-ms:60000}")
        void run() {
            try {
                int queued = reminderService.enqueueReminders();
                if (queued > 0) {
                    log.info("Queued {} pending-request reminders", queued);
                }
            } catch (RuntimeException ex) {
                log.error("Reminder run failed", ex);
            }
        }
    }
}
