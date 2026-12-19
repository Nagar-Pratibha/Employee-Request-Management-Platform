package com.example.employeeplatform.request.service;

import com.example.employeeplatform.audit.entity.AuditLog;
import com.example.employeeplatform.audit.repository.AuditLogRepository;
import com.example.employeeplatform.common.Exceptions.ForbiddenOperationException;
import com.example.employeeplatform.common.Exceptions.NotFoundException;
import com.example.employeeplatform.common.PageResponse;
import com.example.employeeplatform.employee.dto.EmployeeDtos.EmployeeSummaryDto;
import com.example.employeeplatform.request.dto.RequestDtos.HistoryEntryDto;
import com.example.employeeplatform.request.dto.RequestDtos.PrivateRequestDto;
import com.example.employeeplatform.request.dto.RequestDtos.PublicRequestDto;
import com.example.employeeplatform.request.dto.RequestDtos.RequestSummaryDto;
import com.example.employeeplatform.request.dto.RequestDtos.RequestTypeDto;
import com.example.employeeplatform.request.entity.EmployeeRequest;
import com.example.employeeplatform.request.enums.RequestStatus;
import com.example.employeeplatform.request.repository.EmployeeRequestRepository;
import com.example.employeeplatform.request.repository.RequestTypeRepository;
import com.example.employeeplatform.security.AuthenticatedEmployee;
import com.example.employeeplatform.security.RequestAccessPolicy;
import jakarta.persistence.criteria.Join;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-side request operations with privacy enforcement (design doc 2.4, 9). */
@Service
@Transactional(readOnly = true)
public class RequestQueryService {

    private final EmployeeRequestRepository requestRepository;
    private final RequestTypeRepository requestTypeRepository;
    private final AuditLogRepository auditLogRepository;
    private final RequestAccessPolicy accessPolicy;
    private final RequestViewMapper viewMapper;

    public RequestQueryService(EmployeeRequestRepository requestRepository,
                               RequestTypeRepository requestTypeRepository,
                               AuditLogRepository auditLogRepository,
                               RequestAccessPolicy accessPolicy,
                               RequestViewMapper viewMapper) {
        this.requestRepository = requestRepository;
        this.requestTypeRepository = requestTypeRepository;
        this.auditLogRepository = auditLogRepository;
        this.accessPolicy = accessPolicy;
        this.viewMapper = viewMapper;
    }

    public List<RequestTypeDto> activeTypes() {
        return requestTypeRepository.findByActiveTrueOrderByIdAsc().stream().map(RequestTypeDto::of).toList();
    }

    public PageResponse<PrivateRequestDto> myRequests(AuthenticatedEmployee actor, RequestStatus status,
                                                      int page, int size) {
        Pageable pageable = PageResponse.pageable(page, size, Sort.by(Sort.Direction.DESC, "submittedAt"));
        Page<EmployeeRequest> result = status == null
                ? requestRepository.findByEmployeeId(actor.id(), pageable)
                : requestRepository.findByEmployeeIdAndStatus(actor.id(), status, pageable);
        return toPage(result, actor);
    }

    public PageResponse<PrivateRequestDto> assignedRequests(AuthenticatedEmployee actor, RequestStatus status,
                                                            int page, int size) {
        Sort sort = status == RequestStatus.PENDING
                ? Sort.by(Sort.Direction.ASC, "submittedAt")
                : Sort.by(Sort.Direction.DESC, "submittedAt");
        Pageable pageable = PageResponse.pageable(page, size, sort);
        Page<EmployeeRequest> result = status == null
                ? requestRepository.findByAssignedApproverId(actor.id(), pageable)
                : requestRepository.findByAssignedApproverIdAndStatus(actor.id(), status, pageable);
        return toPage(result, actor);
    }

    /**
     * Team-wide view. Returns {@link PublicRequestDto} only, so reason, comments and other
     * private details are never serialized, regardless of the caller.
     */
    public PageResponse<PublicRequestDto> publicRequests(LocalDate from, LocalDate to, String typeCode,
                                                         RequestStatus status, String employeeName,
                                                         int page, int size) {
        Specification<EmployeeRequest> spec = (root, q, cb) -> cb.conjunction();
        if (from != null) {
            spec = spec.and((root, q, cb) -> cb.greaterThanOrEqualTo(root.get("endDate"), from));
        }
        if (to != null) {
            spec = spec.and((root, q, cb) -> cb.lessThanOrEqualTo(root.get("startDate"), to));
        }
        if (typeCode != null && !typeCode.isBlank()) {
            String code = typeCode.trim().toUpperCase();
            spec = spec.and((root, q, cb) -> cb.equal(root.join("requestType").get("code"), code));
        }
        if (status != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("status"), status));
        }
        if (employeeName != null && !employeeName.isBlank()) {
            String term = "%" + employeeName.trim().toLowerCase() + "%";
            spec = spec.and((root, q, cb) -> {
                Join<Object, Object> employee = root.join("employee");
                return cb.like(cb.lower(employee.get("name")), term);
            });
        }
        Pageable pageable = PageResponse.pageable(page, size,
                Sort.by(Sort.Direction.DESC, "startDate").and(Sort.by("id")));
        return PageResponse.of(requestRepository.findAll(spec, pageable), PublicRequestDto::of);
    }

    public PrivateRequestDto requestDetails(AuthenticatedEmployee actor, Long requestId) {
        EmployeeRequest r = loadAuthorized(actor, requestId);
        return viewMapper.toPrivate(r, actor);
    }

    public List<HistoryEntryDto> history(AuthenticatedEmployee actor, Long requestId) {
        loadAuthorized(actor, requestId);
        List<HistoryEntryDto> entries = new ArrayList<>();
        for (AuditLog log : auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtAscIdAsc(
                AuditLog.ENTITY_REQUEST, requestId)) {
            entries.add(new HistoryEntryDto(log.getAction(), EmployeeSummaryDto.of(log.getActor()),
                    log.getCreatedAt(), log.getMetadata() == null ? Map.of() : log.getMetadata()));
        }
        return entries;
    }

    public RequestSummaryDto summary(AuthenticatedEmployee actor) {
        return new RequestSummaryDto(
                requestRepository.countByEmployeeIdAndStatus(actor.id(), RequestStatus.PENDING),
                requestRepository.countByAssignedApproverIdAndStatus(actor.id(), RequestStatus.PENDING));
    }

    private EmployeeRequest loadAuthorized(AuthenticatedEmployee actor, Long requestId) {
        EmployeeRequest r = requestRepository.findDetailedById(requestId)
                .orElseThrow(() -> new NotFoundException("Request not found."));
        if (!accessPolicy.canViewPrivateDetails(r, actor)) {
            throw new ForbiddenOperationException("You are not authorized to view the details of this request.");
        }
        return r;
    }

    private PageResponse<PrivateRequestDto> toPage(Page<EmployeeRequest> result, AuthenticatedEmployee actor) {
        return new PageResponse<>(viewMapper.toPrivate(result, actor), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }
}
