package com.example.employeeplatform.request.entity;

import com.example.employeeplatform.employee.entity.Employee;
import com.example.employeeplatform.request.enums.RequestStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Central request record (design doc 5.5 / 12.1).
 *
 * <p>The owner, assigned approver and submission timestamp are immutable once persisted
 * ({@code updatable = false}). Status changes and edits are performed through guarded
 * conditional UPDATE statements in {@code EmployeeRequestRepository}.
 */
@Entity
@Table(name = "employee_requests")
public class EmployeeRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id", nullable = false, updatable = false)
    private Employee employee;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "request_type_id", nullable = false)
    private RequestType requestType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_approver_id", nullable = false, updatable = false)
    private Employee assignedApprover;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(columnDefinition = "text")
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private RequestStatus status = RequestStatus.PENDING;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected EmployeeRequest() {
    }

    public EmployeeRequest(Employee employee, RequestType requestType, Employee assignedApprover,
                           LocalDate startDate, LocalDate endDate, String reason, Instant now) {
        this.employee = employee;
        this.requestType = requestType;
        this.assignedApprover = assignedApprover;
        this.startDate = startDate;
        this.endDate = endDate;
        this.reason = reason;
        this.status = RequestStatus.PENDING;
        this.submittedAt = now;
        this.updatedAt = now;
    }

    public boolean isOwnedBy(Long employeeId) {
        return employee.getId().equals(employeeId);
    }

    public boolean isAssignedTo(Long employeeId) {
        return assignedApprover.getId().equals(employeeId);
    }

    public Long getId() {
        return id;
    }

    public Employee getEmployee() {
        return employee;
    }

    public RequestType getRequestType() {
        return requestType;
    }

    public Employee getAssignedApprover() {
        return assignedApprover;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public String getReason() {
        return reason;
    }

    public RequestStatus getStatus() {
        return status;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
