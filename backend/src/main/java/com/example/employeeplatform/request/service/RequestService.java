package com.example.employeeplatform.request.service;

import com.example.employeeplatform.audit.entity.AuditAction;
import com.example.employeeplatform.audit.entity.AuditLog;
import com.example.employeeplatform.audit.service.AuditService;
import com.example.employeeplatform.common.Exceptions.BusinessValidationException;
import com.example.employeeplatform.common.Exceptions.ConflictException;
import com.example.employeeplatform.common.Exceptions.ForbiddenOperationException;
import com.example.employeeplatform.common.Exceptions.NotFoundException;
import com.example.employeeplatform.employee.entity.Employee;
import com.example.employeeplatform.employee.entity.RoleName;
import com.example.employeeplatform.employee.repository.EmployeeRepository;
import com.example.employeeplatform.notification.entity.NotificationType;
import com.example.employeeplatform.notification.service.OutboxService;
import com.example.employeeplatform.request.dto.RequestDtos.CreateRequestDto;
import com.example.employeeplatform.request.dto.RequestDtos.PrivateRequestDto;
import com.example.employeeplatform.request.dto.RequestDtos.UpdateRequestDto;
import com.example.employeeplatform.request.entity.EmployeeRequest;
import com.example.employeeplatform.request.entity.RequestType;
import com.example.employeeplatform.request.enums.RequestStatus;
import com.example.employeeplatform.request.repository.EmployeeRequestRepository;
import com.example.employeeplatform.request.repository.RequestTypeRepository;
import com.example.employeeplatform.security.AuthenticatedEmployee;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Employee-side request workflows: submit, edit while pending, cancel (design doc 2.1, 2.2, 8).
 * Every method is transactional: the request change, its audit record and its outbox event
 * commit atomically.
 */
@Service
public class RequestService {

    private static final EnumSet<RequestStatus> ACTIVE_STATUSES =
            EnumSet.of(RequestStatus.PENDING, RequestStatus.APPROVED);

    private final EmployeeRequestRepository requestRepository;
    private final RequestTypeRepository requestTypeRepository;
    private final EmployeeRepository employeeRepository;
    private final AuditService auditService;
    private final OutboxService outboxService;
    private final RequestViewMapper viewMapper;
    private final Clock clock;

    public RequestService(EmployeeRequestRepository requestRepository,
                          RequestTypeRepository requestTypeRepository,
                          EmployeeRepository employeeRepository,
                          AuditService auditService,
                          OutboxService outboxService,
                          RequestViewMapper viewMapper,
                          Clock clock) {
        this.requestRepository = requestRepository;
        this.requestTypeRepository = requestTypeRepository;
        this.employeeRepository = employeeRepository;
        this.auditService = auditService;
        this.outboxService = outboxService;
        this.viewMapper = viewMapper;
        this.clock = clock;
    }

    @Transactional
    public PrivateRequestDto submit(AuthenticatedEmployee actor, CreateRequestDto body) {
        Employee employee = employeeRepository.findWithDetailsById(actor.id())
                .orElseThrow(() -> new NotFoundException("Employee not found."));
        if (!employee.isActive()) {
            throw new ForbiddenOperationException("Inactive employees cannot submit requests.");
        }
        RequestType type = activeType(body.requestTypeId());
        Employee approver = resolveApprover(employee);
        assertNoOverlap(employee.getId(), body.startDate(), body.endDate(), null);

        Instant now = Instant.now(clock);
        EmployeeRequest request = requestRepository.save(new EmployeeRequest(
                employee, type, approver, body.startDate(), body.endDate(), normalize(body.reason()), now));

        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("requestType", type.getCode());
        meta.put("startDate", body.startDate().toString());
        meta.put("endDate", body.endDate().toString());
        meta.put("assignedApproverId", approver.getId());
        auditService.record(actor.id(), AuditAction.REQUEST_CREATED, AuditLog.ENTITY_REQUEST, request.getId(), meta);

        outboxService.enqueue(NotificationType.NEW_REQUEST, request.getId(), List.of(approver.getId()),
                "%s submitted a %s request (%s to %s) for your approval."
                        .formatted(employee.getName(), type.getName(), body.startDate(), body.endDate()));

        return viewMapper.toPrivate(request, actor);
    }

    @Transactional
    public PrivateRequestDto update(AuthenticatedEmployee actor, Long requestId, UpdateRequestDto body) {
        EmployeeRequest current = loadOwnedPending(actor, requestId, "edit");
        RequestType newType = activeType(body.requestTypeId());
        assertNoOverlap(actor.id(), body.startDate(), body.endDate(), requestId);

        // Capture old values before the bulk update clears the persistence context.
        String oldType = current.getRequestType().getCode();
        LocalDate oldStart = current.getStartDate();
        LocalDate oldEnd = current.getEndDate();
        String oldReason = current.getReason();
        Long approverId = current.getAssignedApprover().getId();
        String ownerName = current.getEmployee().getName();
        String newReason = normalize(body.reason());

        int updated = requestRepository.updatePending(requestId, actor.id(), body.version(), newType,
                body.startDate(), body.endDate(), newReason, Instant.now(clock));
        if (updated != 1) {
            throw new ConflictException(
                    "The request was modified or decided by someone else. Reload and try again.");
        }

        List<String> changed = new ArrayList<>();
        Map<String, Object> meta = new LinkedHashMap<>();
        if (!oldType.equals(newType.getCode())) {
            changed.add("requestType");
            meta.put("requestType", Map.of("from", oldType, "to", newType.getCode()));
        }
        if (!oldStart.equals(body.startDate())) {
            changed.add("startDate");
            meta.put("startDate", Map.of("from", oldStart.toString(), "to", body.startDate().toString()));
        }
        if (!oldEnd.equals(body.endDate())) {
            changed.add("endDate");
            meta.put("endDate", Map.of("from", oldEnd.toString(), "to", body.endDate().toString()));
        }
        if (!Objects.equals(oldReason, newReason)) {
            changed.add("reason"); // record the fact only, never the private text
        }
        meta.put("changedFields", changed);
        auditService.record(actor.id(), AuditAction.REQUEST_UPDATED, AuditLog.ENTITY_REQUEST, requestId, meta);

        if (!changed.isEmpty()) {
            outboxService.enqueue(NotificationType.REQUEST_UPDATED, requestId, List.of(approverId),
                    "%s updated their %s request (now %s to %s)."
                            .formatted(ownerName, newType.getName(), body.startDate(), body.endDate()));
        }
        return viewMapper.toPrivate(reload(requestId), actor);
    }

    @Transactional
    public PrivateRequestDto cancel(AuthenticatedEmployee actor, Long requestId) {
        EmployeeRequest current = loadOwnedPending(actor, requestId, "cancel");
        Long approverId = current.getAssignedApprover().getId();
        String ownerName = current.getEmployee().getName();
        String typeName = current.getRequestType().getName();
        LocalDate start = current.getStartDate();
        LocalDate end = current.getEndDate();

        int updated = requestRepository.cancelPending(requestId, actor.id(), Instant.now(clock));
        if (updated != 1) {
            throw new ConflictException("The request is no longer pending and cannot be cancelled.");
        }
        auditService.record(actor.id(), AuditAction.REQUEST_CANCELLED, AuditLog.ENTITY_REQUEST, requestId,
                Map.of("previousStatus", RequestStatus.PENDING.name()));
        outboxService.enqueue(NotificationType.REQUEST_CANCELLED, requestId, List.of(approverId),
                "%s cancelled their %s request (%s to %s).".formatted(ownerName, typeName, start, end));
        return viewMapper.toPrivate(reload(requestId), actor);
    }

    /**
     * Approver = the employee's current reporting manager, captured at submission and never
     * changed afterwards (design doc 2.1).
     */
    private Employee resolveApprover(Employee employee) {
        Employee manager = employee.getManager();
        if (manager == null) {
            throw new BusinessValidationException(
                    "You do not have a reporting manager assigned, so the request cannot be routed for "
                            + "approval. Please contact HR or an administrator.");
        }
        Employee approver = employeeRepository.findWithDetailsById(manager.getId())
                .orElseThrow(() -> new BusinessValidationException("Your reporting manager could not be found."));
        if (!approver.isActive()) {
            throw new BusinessValidationException(
                    "Your reporting manager is inactive. Please contact HR to update your reporting line.");
        }
        if (!approver.hasRole(RoleName.MANAGER)) {
            throw new BusinessValidationException(
                    "Your reporting manager is not authorized to approve requests. Please contact HR.");
        }
        if (approver.getId().equals(employee.getId())) {
            throw new BusinessValidationException("An employee cannot approve their own request.");
        }
        return approver;
    }

    private RequestType activeType(Long typeId) {
        RequestType type = requestTypeRepository.findById(typeId)
                .orElseThrow(() -> new BusinessValidationException("Unknown request type."));
        if (!type.isActive()) {
            throw new BusinessValidationException("This request type is not currently available.");
        }
        return type;
    }

    private void assertNoOverlap(Long employeeId, LocalDate start, LocalDate end, Long excludeId) {
        if (requestRepository.existsOverlapping(employeeId, start, end, ACTIVE_STATUSES, excludeId)) {
            throw new BusinessValidationException(
                    "These dates overlap with another pending or approved request of yours.");
        }
    }

    private EmployeeRequest loadOwnedPending(AuthenticatedEmployee actor, Long requestId, String verb) {
        EmployeeRequest r = reload(requestId);
        if (!r.isOwnedBy(actor.id())) {
            throw new ForbiddenOperationException("You can only " + verb + " your own requests.");
        }
        if (r.getStatus() != RequestStatus.PENDING) {
            throw new ConflictException("This request is " + r.getStatus().name().toLowerCase()
                    + " and is now read-only.");
        }
        return r;
    }

    private EmployeeRequest reload(Long requestId) {
        return requestRepository.findDetailedById(requestId)
                .orElseThrow(() -> new NotFoundException("Request not found."));
    }

    private static String normalize(String reason) {
        if (reason == null) {
            return null;
        }
        String trimmed = reason.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
