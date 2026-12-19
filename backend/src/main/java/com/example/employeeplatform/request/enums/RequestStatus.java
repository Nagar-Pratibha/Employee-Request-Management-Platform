package com.example.employeeplatform.request.enums;

/** Request lifecycle (design doc 2.6). Only PENDING requests are mutable. */
public enum RequestStatus {
    PENDING,
    APPROVED,
    REJECTED,
    CANCELLED;

    public boolean isFinal() {
        return this != PENDING;
    }
}
