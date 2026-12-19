package com.example.employeeplatform.approval.controller;

import com.example.employeeplatform.approval.dto.DecisionRequest;
import com.example.employeeplatform.approval.entity.Decision;
import com.example.employeeplatform.approval.service.ApprovalService;
import com.example.employeeplatform.common.PageResponse;
import com.example.employeeplatform.request.dto.RequestDtos.PrivateRequestDto;
import com.example.employeeplatform.request.enums.RequestStatus;
import com.example.employeeplatform.request.service.RequestQueryService;
import com.example.employeeplatform.security.AuthenticatedEmployee;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Manager dashboard endpoints. Requires the MANAGER role (see SecurityConfig). */
@RestController
@RequestMapping("/api/manager/requests")
public class ManagerController {

    private final RequestQueryService queryService;
    private final ApprovalService approvalService;

    public ManagerController(RequestQueryService queryService, ApprovalService approvalService) {
        this.queryService = queryService;
        this.approvalService = approvalService;
    }

    @GetMapping
    public PageResponse<PrivateRequestDto> assigned(@AuthenticationPrincipal AuthenticatedEmployee me,
                                                    @RequestParam(required = false) RequestStatus status,
                                                    @RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "20") int size) {
        return queryService.assignedRequests(me, status, page, size);
    }

    @GetMapping("/pending")
    public PageResponse<PrivateRequestDto> pending(@AuthenticationPrincipal AuthenticatedEmployee me,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        return queryService.assignedRequests(me, RequestStatus.PENDING, page, size);
    }

    @PostMapping("/{id}/approve")
    public PrivateRequestDto approve(@AuthenticationPrincipal AuthenticatedEmployee me, @PathVariable Long id,
                                     @Valid @RequestBody(required = false) DecisionRequest body) {
        return approvalService.decide(me, id, Decision.APPROVED, body == null ? null : body.comments());
    }

    @PostMapping("/{id}/reject")
    public PrivateRequestDto reject(@AuthenticationPrincipal AuthenticatedEmployee me, @PathVariable Long id,
                                    @Valid @RequestBody(required = false) DecisionRequest body) {
        return approvalService.decide(me, id, Decision.REJECTED, body == null ? null : body.comments());
    }
}
