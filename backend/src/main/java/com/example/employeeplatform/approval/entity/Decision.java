package com.example.employeeplatform.approval.entity;

import com.example.employeeplatform.request.enums.RequestStatus;

/** Final decisions a manager can record (design doc 5.6). */
public enum Decision {
    APPROVED,
    REJECTED;

    public RequestStatus toStatus() {
        return this == APPROVED ? RequestStatus.APPROVED : RequestStatus.REJECTED;
    }
}
