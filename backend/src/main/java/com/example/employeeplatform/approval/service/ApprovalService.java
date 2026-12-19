package com.example.employeeplatform.approval.service;

import com.example.employeeplatform.approval.entity.ApprovalHistory;
import com.example.employeeplatform.approval.entity.Decision;
import com.example.employeeplatform.approval.repository.ApprovalHistoryRepository;
import com.example.employeeplatform.audit.entity.AuditAction;
import com.example.employeeplatform.audit.entity.AuditLog;
import com.example.employeeplatform.audit.service.AuditService;
import com.example.employeeplatform.common.Exceptions.ConflictException;
import com.example.employeeplatform.common.Exceptions.ForbiddenOperationException;
import com.example.employeeplatform.common.Exceptions.NotFoundException;
import com.example.employeeplatform.employee.entity.Employee;
import com.example.employeeplatform.employee.entity.RoleName;
import com.example.employeeplatform.notification.entity.NotificationType;
import com.example.employeeplatform.notification.service.OutboxService;
import com.example.employeeplatform.request.dto.RequestDtos.PrivateRequestDto;
import com.example.employeeplatform.request.entity.EmployeeRequest;
import com.example.employeeplatform.request.enums.RequestStatus;
import com.example.employeeplatform.request.repository.EmployeeRequestRepository;
import com.example.employeeplatform.request.service.RequestViewMapper;
import com.example.employeeplatform.security.AuthenticatedEmployee;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Approval workflow (design doc 2.3, 8.2, 8.3, 11). In one transaction:
 * <ol>
 *   <li>verify the caller is the assigned approver and not the owner,</li>
 *   <li>verify the request is PENDING,</li>
 *   <li>guarded status UPDATE (exactly one row must change),</li>
 *   <li>insert the approval-history record (unique per request),</li>
 *   <li>insert the audit record,</li>
 *   <li>insert the notification outbox event.</li>
 * </ol>
 * Concurrent decisions on the same request are serialized by the row lock taken by the guarded
 * UPDATE; the loser sees zero updated rows and receives HTTP 409.
 */
@Service
public class ApprovalService {

    public static final int MAX_COMMENTS = 2000;

    private final EmployeeRequestRepository requestRepository;
    private final ApprovalHistoryRepository approvalHistoryRepository;
    private final AuditService auditService;
    private final OutboxService outboxService;
    private final RequestViewMapper viewMapper;
    private final EntityManager entityManager;
    private final Clock clock;

    public ApprovalService(EmployeeRequestRepository requestRepository,
                           ApprovalHistoryRepository approvalHistoryRepository,
                           AuditService auditService,
                           OutboxService outboxService,
                           RequestViewMapper viewMapper,
                           EntityManager entityManager,
                           Clock clock) {
        this.requestRepository = requestRepository;
        this.approvalHistoryRepository = approvalHistoryRepository;
        this.auditService = auditService;
        this.outboxService = outboxService;
        this.viewMapper = viewMapper;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    @Transactional
    public PrivateRequestDto decide(AuthenticatedEmployee actor, Long requestId, Decision decision, String comments) {
        if (!actor.hasRole(RoleName.MANAGER)) {
            throw new ForbiddenOperationException("Only managers can approve or reject requests.");
        }
        EmployeeRequest request = requestRepository.findDetailedById(requestId)
                .orElseThrow(() -> new NotFoundException("Request not found."));
        if (request.isOwnedBy(actor.id())) {
            throw new ForbiddenOperationException("You cannot approve or reject your own request.");
        }
        if (!request.isAssignedTo(actor.id())) {
            throw new ForbiddenOperationException("Only the assigned approver can decide this request.");
        }
        if (request.getStatus() != RequestStatus.PENDING) {
            throw new ConflictException("This request is already " + request.getStatus().name().toLowerCase()
                    + "; a final decision cannot be changed.");
        }

        Long ownerId = request.getEmployee().getId();
        String typeName = request.getRequestType().getName();
        LocalDate start = request.getStartDate();
        LocalDate end = request.getEndDate();
        Instant now = Instant.now(clock);

        int updated = requestRepository.decide(requestId, actor.id(), decision.toStatus(), now);
        if (updated != 1) {
            throw new ConflictException("This request was already decided by another action.");
        }
        if (approvalHistoryRepository.existsByRequestId(requestId)) {
            throw new ConflictException("A final decision has already been recorded for this request.");
        }

        String cleanComments = comments == null || comments.isBlank() ? null : comments.trim();
        approvalHistoryRepository.save(new ApprovalHistory(
                entityManager.getReference(EmployeeRequest.class, requestId),
                entityManager.getReference(Employee.class, actor.id()),
                decision, cleanComments, now));

        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("decision", decision.name());
        meta.put("hasComments", cleanComments != null); // comments themselves stay private
        auditService.record(actor.id(),
                decision == Decision.APPROVED ? AuditAction.REQUEST_APPROVED : AuditAction.REQUEST_REJECTED,
                AuditLog.ENTITY_REQUEST, requestId, meta);

        NotificationType type = decision == Decision.APPROVED
                ? NotificationType.REQUEST_APPROVED : NotificationType.REQUEST_REJECTED;
        outboxService.enqueue(type, requestId, List.of(ownerId),
                "Your %s request (%s to %s) was %s by %s."
                        .formatted(typeName, start, end, decision.name().toLowerCase(), actor.name()));

        entityManager.flush();
        EmployeeRequest refreshed = requestRepository.findDetailedById(requestId).orElseThrow();
        return viewMapper.toPrivate(refreshed, actor);
    }
}
