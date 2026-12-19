package com.example.employeeplatform.notification.entity;

/** Outbox delivery lifecycle (design doc 5.9). */
public enum DeliveryStatus {
    PENDING,
    PROCESSING,
    SENT,
    FAILED
}
