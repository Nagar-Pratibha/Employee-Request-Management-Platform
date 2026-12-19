package com.example.employeeplatform.audit.service;

import com.example.employeeplatform.audit.entity.AuditAction;
import com.example.employeeplatform.audit.entity.AuditLog;
import com.example.employeeplatform.audit.repository.AuditLogRepository;
import com.example.employeeplatform.employee.entity.Employee;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes audit entries inside the caller's transaction, so the business change and its audit
 * record commit (or roll back) together.
 */
@Service
public class AuditService {

    private final AuditLogRepository repository;
    private final EntityManager entityManager;
    private final Clock clock;

    public AuditService(AuditLogRepository repository, EntityManager entityManager, Clock clock) {
        this.repository = repository;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    /**
     * @param metadata non-sensitive context only. Never pass request reasons or manager comments.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Long actorId, AuditAction action, String entityType, Long entityId,
                       Map<String, Object> metadata) {
        Employee actorRef = actorId == null ? null : entityManager.getReference(Employee.class, actorId);
        repository.save(new AuditLog(actorRef, action, entityType, entityId, metadata, Instant.now(clock)));
    }
}
