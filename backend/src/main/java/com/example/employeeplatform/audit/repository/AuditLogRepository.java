package com.example.employeeplatform.audit.repository;

import com.example.employeeplatform.audit.entity.AuditLog;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Insert/read only: no update or delete methods are exposed (append-only audit trail). */
public interface AuditLogRepository extends Repository<AuditLog, Long> {

    AuditLog save(AuditLog log);

    @EntityGraph(attributePaths = {"actor"})
    List<AuditLog> findByEntityTypeAndEntityIdOrderByCreatedAtAscIdAsc(String entityType, Long entityId);

    @EntityGraph(attributePaths = {"actor"})
    @Query(value = """
            select a from AuditLog a
            where (:action = '' or a.action = :action)
              and (:entityType = '' or a.entityType = :entityType)
            """,
            countQuery = """
            select count(a) from AuditLog a
            where (:action = '' or a.action = :action)
              and (:entityType = '' or a.entityType = :entityType)
            """)
    Page<AuditLog> search(@Param("action") String action,
                          @Param("entityType") String entityType,
                          Pageable pageable);

    long count();
}
