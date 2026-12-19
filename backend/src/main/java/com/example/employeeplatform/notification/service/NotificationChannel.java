package com.example.employeeplatform.notification.service;

import com.example.employeeplatform.employee.entity.Employee;
import com.example.employeeplatform.notification.entity.NotificationType;

/**
 * Optional external delivery channel (e-mail, chat, ...) invoked by the outbox worker after the
 * in-app notification is stored. Throwing an exception causes the outbox event to be retried.
 */
public interface NotificationChannel {

    void send(Employee recipient, NotificationType type, Long requestId, String message);
}
