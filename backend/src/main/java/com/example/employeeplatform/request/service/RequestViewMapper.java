package com.example.employeeplatform.request.service;

import com.example.employeeplatform.approval.entity.ApprovalHistory;
import com.example.employeeplatform.approval.repository.ApprovalHistoryRepository;
import com.example.employeeplatform.employee.entity.RoleName;
import com.example.employeeplatform.request.dto.RequestDtos.PrivateRequestDto;
import com.example.employeeplatform.request.dto.RequestDtos.RequestPermissions;
import com.example.employeeplatform.request.entity.EmployeeRequest;
import com.example.employeeplatform.request.enums.RequestStatus;
import com.example.employeeplatform.security.AuthenticatedEmployee;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

/**
 * Builds private request views. Callers must have already verified that the viewer is
 * authorized to see private details.
 */
@Component
public class RequestViewMapper {

    private final ApprovalHistoryRepository approvalHistoryRepository;

    public RequestViewMapper(ApprovalHistoryRepository approvalHistoryRepository) {
        this.approvalHistoryRepository = approvalHistoryRepository;
    }

    public PrivateRequestDto toPrivate(EmployeeRequest r, AuthenticatedEmployee viewer) {
        ApprovalHistory decision = r.getStatus() == RequestStatus.APPROVED || r.getStatus() == RequestStatus.REJECTED
                ? approvalHistoryRepository.findByRequestId(r.getId()).orElse(null)
                : null;
        return PrivateRequestDto.of(r, decision, permissions(r, viewer));
    }

    /** Batch variant avoiding one decision lookup per row. */
    public List<PrivateRequestDto> toPrivate(Page<EmployeeRequest> page, AuthenticatedEmployee viewer) {
        List<Long> ids = page.getContent().stream().map(EmployeeRequest::getId).toList();
        Map<Long, ApprovalHistory> decisions = ids.isEmpty() ? Map.of()
                : approvalHistoryRepository.findByRequestIdIn(ids).stream()
                    .collect(Collectors.toMap(h -> h.getRequest().getId(), Function.identity()));
        return page.getContent().stream()
                .map(r -> PrivateRequestDto.of(r, decisions.get(r.getId()), permissions(r, viewer)))
                .toList();
    }

    public RequestPermissions permissions(EmployeeRequest r, AuthenticatedEmployee viewer) {
        boolean pending = r.getStatus() == RequestStatus.PENDING;
        boolean owner = r.isOwnedBy(viewer.id());
        boolean approver = r.isAssignedTo(viewer.id()) && viewer.hasRole(RoleName.MANAGER);
        return new RequestPermissions(pending && owner, pending && owner, pending && approver && !owner);
    }
}
