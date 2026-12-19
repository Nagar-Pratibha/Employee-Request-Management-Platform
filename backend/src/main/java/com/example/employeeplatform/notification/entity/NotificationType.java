package com.example.employeeplatform.notification.entity;

/** Notification categories (design doc 5.7). Also used as outbox event types. */
public enum NotificationType {
    NEW_REQUEST,
    REQUEST_UPDATED,
    REQUEST_APPROVED,
    REQUEST_REJECTED,
    REQUEST_CANCELLED,
    PENDING_REMINDER
}
