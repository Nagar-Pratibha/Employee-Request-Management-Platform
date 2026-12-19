package com.example.employeeplatform.audit.controller;

import com.example.employeeplatform.audit.entity.AuditLog;
import com.example.employeeplatform.audit.repository.AuditLogRepository;
import com.example.employeeplatform.common.PageResponse;
import com.example.employeeplatform.employee.dto.EmployeeDtos.EmployeeSummaryDto;
import java.time.Instant;
import java.util.Map;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only audit trail for ADMIN / HR (see SecurityConfig). No write endpoints exist:
 * audit records are append-only and are created exclusively by business workflows.
 */
@RestController
@RequestMapping("/api/admin/audit-logs")
public class AuditLogController {

    public record AuditLogDto(Long id, EmployeeSummaryDto actor, String action, String entityType,
                              Long entityId, Map<String, Object> metadata, Instant createdAt) {
        static AuditLogDto of(AuditLog a) {
            return new AuditLogDto(a.getId(), EmployeeSummaryDto.of(a.getActor()), a.getAction(),
                    a.getEntityType(), a.getEntityId(), a.getMetadata(), a.getCreatedAt());
        }
    }

    private final AuditLogRepository repository;

    public AuditLogController(AuditLogRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public PageResponse<AuditLogDto> list(@RequestParam(defaultValue = "") String action,
                                          @RequestParam(defaultValue = "") String entityType,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "50") int size) {
        var pageable = PageResponse.pageable(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        return PageResponse.of(repository.search(action.trim().toUpperCase(), entityType.trim().toUpperCase(),
                pageable), AuditLogDto::of);
    }
}
