package com.example.employeeplatform.audit.entity;

/** Audited actions (design doc 5.8). */
public enum AuditAction {
    REQUEST_CREATED,
    REQUEST_UPDATED,
    REQUEST_CANCELLED,
    REQUEST_APPROVED,
    REQUEST_REJECTED,
    EMPLOYEE_CREATED,
    EMPLOYEE_MANAGER_CHANGED,
    EMPLOYEE_ROLES_CHANGED,
    EMPLOYEE_STATUS_CHANGED
}
