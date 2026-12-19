package com.example.employeeplatform.request.dto;

import com.example.employeeplatform.approval.entity.ApprovalHistory;
import com.example.employeeplatform.employee.dto.EmployeeDtos.EmployeeSummaryDto;
import com.example.employeeplatform.request.entity.EmployeeRequest;
import com.example.employeeplatform.request.entity.RequestType;
import com.example.employeeplatform.request.enums.RequestStatus;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

/**
 * Request-module DTOs. Public and private views are separate types so that private fields
 * can never be serialized into a public response (design doc 2.4 / 9).
 */
public final class RequestDtos {

    public static final int MAX_TEXT = 2000;

    private RequestDtos() {
    }

    public record RequestTypeDto(Long id, String code, String name) {
        public static RequestTypeDto of(RequestType t) {
            return new RequestTypeDto(t.getId(), t.getCode(), t.getName());
        }
    }

    /** Public view: visible to every authenticated employee. Contains no private data. */
    public record PublicRequestDto(
            String employeeName,
            String requestType,
            String requestTypeName,
            LocalDate startDate,
            LocalDate endDate,
            RequestStatus status) {

        public static PublicRequestDto of(EmployeeRequest r) {
            return new PublicRequestDto(r.getEmployee().getName(), r.getRequestType().getCode(),
                    r.getRequestType().getName(), r.getStartDate(), r.getEndDate(), r.getStatus());
        }
    }

    /** Final decision including private manager comments. Only for authorized viewers. */
    public record DecisionDto(
            String decision,
            EmployeeSummaryDto decidedBy,
            Instant decidedAt,
            String comments) {

        public static DecisionDto of(ApprovalHistory h) {
            return h == null ? null : new DecisionDto(h.getDecision().name(),
                    EmployeeSummaryDto.of(h.getApprover()), h.getDecidedAt(), h.getComments());
        }
    }

    /** What the current viewer may do with the request; computed server-side. */
    public record RequestPermissions(boolean canEdit, boolean canCancel, boolean canDecide) {
    }

    /** Private view: owner, assigned approver and policy-authorized roles only. */
    public record PrivateRequestDto(
            Long id,
            EmployeeSummaryDto employee,
            RequestTypeDto requestType,
            LocalDate startDate,
            LocalDate endDate,
            String reason,
            RequestStatus status,
            EmployeeSummaryDto assignedApprover,
            Instant submittedAt,
            Instant updatedAt,
            Long version,
            DecisionDto decision,
            RequestPermissions permissions) {

        public static PrivateRequestDto of(EmployeeRequest r, ApprovalHistory decision,
                                           RequestPermissions permissions) {
            return new PrivateRequestDto(r.getId(), EmployeeSummaryDto.of(r.getEmployee()),
                    RequestTypeDto.of(r.getRequestType()), r.getStartDate(), r.getEndDate(),
                    r.getReason(), r.getStatus(), EmployeeSummaryDto.of(r.getAssignedApprover()),
                    r.getSubmittedAt(), r.getUpdatedAt(), r.getVersion(), DecisionDto.of(decision),
                    permissions);
        }
    }

    /**
     * Submission payload. Owner, approver, status and timestamps are deliberately absent: they
     * are derived on the server. Unknown JSON properties are rejected.
     */
    public record CreateRequestDto(
            @NotNull(message = "Request type is required") Long requestTypeId,
            @NotNull(message = "Start date is required") LocalDate startDate,
            @NotNull(message = "End date is required") LocalDate endDate,
            @Size(max = MAX_TEXT, message = "Reason must be at most 2000 characters") String reason) {

        @JsonIgnore
        @AssertTrue(message = "End date must be on or after the start date")
        public boolean isDateRangeValid() {
            return startDate == null || endDate == null || !endDate.isBefore(startDate);
        }
    }

    /** Edit payload: only the editable fields (design doc 2.2) plus the expected version. */
    public record UpdateRequestDto(
            @NotNull(message = "Request type is required") Long requestTypeId,
            @NotNull(message = "Start date is required") LocalDate startDate,
            @NotNull(message = "End date is required") LocalDate endDate,
            @Size(max = MAX_TEXT, message = "Reason must be at most 2000 characters") String reason,
            @NotNull(message = "Version is required for optimistic locking") Long version) {

        @JsonIgnore
        @AssertTrue(message = "End date must be on or after the start date")
        public boolean isDateRangeValid() {
            return startDate == null || endDate == null || !endDate.isBefore(startDate);
        }
    }

    /** One entry of a request's timeline. Metadata never includes reason text or comments. */
    public record HistoryEntryDto(
            String action,
            EmployeeSummaryDto actor,
            Instant timestamp,
            Map<String, Object> details) {
    }

    public record RequestSummaryDto(long myPending, long awaitingMyDecision) {
    }
}
