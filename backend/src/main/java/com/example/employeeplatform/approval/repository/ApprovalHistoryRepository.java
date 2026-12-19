package com.example.employeeplatform.approval.repository;

import com.example.employeeplatform.approval.entity.ApprovalHistory;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.Repository;

/**
 * Deliberately extends {@link Repository} rather than JpaRepository: only insert and read
 * operations are exposed, so application code cannot update or delete decisions.
 */
public interface ApprovalHistoryRepository extends Repository<ApprovalHistory, Long> {

    ApprovalHistory save(ApprovalHistory history);

    @EntityGraph(attributePaths = {"approver"})
    Optional<ApprovalHistory> findByRequestId(Long requestId);

    @EntityGraph(attributePaths = {"approver"})
    List<ApprovalHistory> findByRequestIdIn(Collection<Long> requestIds);

    boolean existsByRequestId(Long requestId);

    long count();
}
