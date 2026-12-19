package com.example.employeeplatform.approval.entity;

import com.example.employeeplatform.employee.entity.Employee;
import com.example.employeeplatform.request.entity.EmployeeRequest;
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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.Immutable;

/**
 * Official, immutable decision record. One row per request (unique request_id).
 * Marked {@link Immutable} in Hibernate and protected by a database trigger (V9).
 */
@Entity
@Immutable
@Table(name = "approval_history")
public class ApprovalHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "request_id", nullable = false, unique = true, updatable = false)
    private EmployeeRequest request;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approver_id", nullable = false, updatable = false)
    private Employee approver;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30, updatable = false)
    private Decision decision;

    @Column(columnDefinition = "text", updatable = false)
    private String comments;

    @Column(name = "decided_at", nullable = false, updatable = false)
    private Instant decidedAt;

    protected ApprovalHistory() {
    }

    public ApprovalHistory(EmployeeRequest request, Employee approver, Decision decision,
                           String comments, Instant decidedAt) {
        this.request = request;
        this.approver = approver;
        this.decision = decision;
        this.comments = comments;
        this.decidedAt = decidedAt;
    }

    public Long getId() {
        return id;
    }

    public EmployeeRequest getRequest() {
        return request;
    }

    public Employee getApprover() {
        return approver;
    }

    public Decision getDecision() {
        return decision;
    }

    public String getComments() {
        return comments;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }
}
