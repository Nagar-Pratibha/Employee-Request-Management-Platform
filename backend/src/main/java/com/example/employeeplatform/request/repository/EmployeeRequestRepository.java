package com.example.employeeplatform.request.repository;

import com.example.employeeplatform.request.entity.EmployeeRequest;
import com.example.employeeplatform.request.entity.RequestType;
import com.example.employeeplatform.request.enums.RequestStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmployeeRequestRepository
        extends JpaRepository<EmployeeRequest, Long>, JpaSpecificationExecutor<EmployeeRequest> {

    @EntityGraph(attributePaths = {"employee", "requestType", "assignedApprover"})
    @Query("select r from EmployeeRequest r where r.id = :id")
    Optional<EmployeeRequest> findDetailedById(@Param("id") Long id);

    @Override
    @EntityGraph(attributePaths = {"employee", "requestType"})
    Page<EmployeeRequest> findAll(Specification<EmployeeRequest> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"employee", "requestType", "assignedApprover"})
    Page<EmployeeRequest> findByEmployeeId(Long employeeId, Pageable pageable);

    @EntityGraph(attributePaths = {"employee", "requestType", "assignedApprover"})
    Page<EmployeeRequest> findByEmployeeIdAndStatus(Long employeeId, RequestStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"employee", "requestType", "assignedApprover"})
    Page<EmployeeRequest> findByAssignedApproverId(Long approverId, Pageable pageable);

    @EntityGraph(attributePaths = {"employee", "requestType", "assignedApprover"})
    Page<EmployeeRequest> findByAssignedApproverIdAndStatus(Long approverId, RequestStatus status,
                                                            Pageable pageable);

    long countByEmployeeIdAndStatus(Long employeeId, RequestStatus status);

    long countByAssignedApproverIdAndStatus(Long approverId, RequestStatus status);

    /** Detects overlap with the employee's other active (pending or approved) requests. */
    @Query("""
            select count(r) > 0 from EmployeeRequest r
            where r.employee.id = :employeeId
              and r.status in :statuses
              and r.startDate <= :endDate and r.endDate >= :startDate
              and (:excludeId is null or r.id <> :excludeId)
            """)
    boolean existsOverlapping(@Param("employeeId") Long employeeId,
                              @Param("startDate") LocalDate startDate,
                              @Param("endDate") LocalDate endDate,
                              @Param("statuses") Collection<RequestStatus> statuses,
                              @Param("excludeId") Long excludeId);

    /**
     * Guarded edit (design doc 8.1). Ownership, PENDING status and the expected version are
     * part of the WHERE clause; the assigned approver is deliberately not updatable.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update EmployeeRequest r
               set r.requestType = :requestType,
                   r.startDate = :startDate,
                   r.endDate = :endDate,
                   r.reason = :reason,
                   r.updatedAt = :now,
                   r.version = r.version + 1
             where r.id = :requestId
               and r.employee.id = :employeeId
               and r.status = com.example.employeeplatform.request.enums.RequestStatus.PENDING
               and r.version = :expectedVersion
            """)
    int updatePending(@Param("requestId") Long requestId,
                      @Param("employeeId") Long employeeId,
                      @Param("expectedVersion") Long expectedVersion,
                      @Param("requestType") RequestType requestType,
                      @Param("startDate") LocalDate startDate,
                      @Param("endDate") LocalDate endDate,
                      @Param("reason") String reason,
                      @Param("now") Instant now);

    /** Guarded decision (design doc 8.2 / 8.3): only the assigned approver, only while PENDING. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update EmployeeRequest r
               set r.status = :newStatus,
                   r.updatedAt = :now,
                   r.version = r.version + 1
             where r.id = :requestId
               and r.assignedApprover.id = :approverId
               and r.status = com.example.employeeplatform.request.enums.RequestStatus.PENDING
            """)
    int decide(@Param("requestId") Long requestId,
               @Param("approverId") Long approverId,
               @Param("newStatus") RequestStatus newStatus,
               @Param("now") Instant now);

    /** Guarded cancellation (design doc 8.4): only the owner, only while PENDING. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update EmployeeRequest r
               set r.status = com.example.employeeplatform.request.enums.RequestStatus.CANCELLED,
                   r.updatedAt = :now,
                   r.version = r.version + 1
             where r.id = :requestId
               and r.employee.id = :employeeId
               and r.status = com.example.employeeplatform.request.enums.RequestStatus.PENDING
            """)
    int cancelPending(@Param("requestId") Long requestId,
                      @Param("employeeId") Long employeeId,
                      @Param("now") Instant now);

    /** Pending requests old enough to warrant an approver reminder. */
    @EntityGraph(attributePaths = {"employee", "requestType", "assignedApprover"})
    @Query("""
            select r from EmployeeRequest r
            where r.status = com.example.employeeplatform.request.enums.RequestStatus.PENDING
              and r.submittedAt <= :submittedBefore
            order by r.submittedAt asc
            """)
    List<EmployeeRequest> findPendingSubmittedBefore(@Param("submittedBefore") Instant submittedBefore);
}
