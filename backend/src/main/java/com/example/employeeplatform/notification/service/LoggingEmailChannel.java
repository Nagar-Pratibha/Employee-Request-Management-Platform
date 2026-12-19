package com.example.employeeplatform.notification.service;

import com.example.employeeplatform.employee.entity.Employee;
import com.example.employeeplatform.notification.entity.NotificationType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Placeholder e-mail channel: logs what would be sent. Replace with an SMTP / company
 * messaging integration once approved by IT.
 */
@Component
@ConditionalOnProperty(name = "app.notifications.email-log.enabled", havingValue = "true", matchIfMissing = true)
public class LoggingEmailChannel implements NotificationChannel {

    private static final Logger log = LoggerFactory.getLogger(LoggingEmailChannel.class);

    @Override
    public void send(Employee recipient, NotificationType type, Long requestId, String message) {
        log.info("[email] to={} type={} request={} message=\"{}\"",
                recipient.getEmail(), type, requestId, message);
    }
}
