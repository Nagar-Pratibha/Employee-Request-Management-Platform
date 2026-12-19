package com.example.employeeplatform.approval;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.employeeplatform.approval.entity.Decision;
import com.example.employeeplatform.approval.repository.ApprovalHistoryRepository;
import com.example.employeeplatform.approval.service.ApprovalService;
import com.example.employeeplatform.audit.service.AuditService;
import com.example.employeeplatform.common.Exceptions.ConflictException;
import com.example.employeeplatform.common.Exceptions.ForbiddenOperationException;
import com.example.employeeplatform.common.Exceptions.NotFoundException;
import com.example.employeeplatform.employee.entity.Employee;
import com.example.employeeplatform.employee.entity.RoleName;
import com.example.employeeplatform.notification.service.OutboxService;
import com.example.employeeplatform.request.entity.EmployeeRequest;
import com.example.employeeplatform.request.enums.RequestStatus;
import com.example.employeeplatform.request.repository.EmployeeRequestRepository;
import com.example.employeeplatform.request.service.RequestViewMapper;
import com.example.employeeplatform.security.AuthenticatedEmployee;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Unit tests of the approval guard rules with mocked collaborators. */
@ExtendWith(MockitoExtension.class)
class ApprovalServiceTest {

    @Mock private EmployeeRequestRepository requestRepository;
    @Mock private ApprovalHistoryRepository historyRepository;
    @Mock private AuditService auditService;
    @Mock private OutboxService outboxService;
    @Mock private RequestViewMapper viewMapper;
    @Mock private EntityManager entityManager;

    private ApprovalService service;

    private final AuthenticatedEmployee managerPrincipal =
            new AuthenticatedEmployee(10L, "m@x", "Manager", "h", true, EnumSet.of(RoleName.EMPLOYEE, RoleName.MANAGER));

    @BeforeEach
    void setUp() {
        service = new ApprovalService(requestRepository, historyRepository, auditService, outboxService,
                viewMapper, entityManager, Clock.fixed(Instant.parse("2027-01-01T00:00:00Z"), ZoneOffset.UTC));
    }

    private EmployeeRequest request(long ownerId, long approverId, RequestStatus status) {
        EmployeeRequest r = mock(EmployeeRequest.class);
        Employee owner = mock(Employee.class);
        when(r.isOwnedBy(any())).thenAnswer(inv -> inv.getArgument(0).equals(ownerId));
        org.mockito.Mockito.lenient().when(r.isAssignedTo(any()))
                .thenAnswer(inv -> inv.getArgument(0).equals(approverId));
        org.mockito.Mockito.lenient().when(r.getStatus()).thenReturn(status);
        org.mockito.Mockito.lenient().when(r.getEmployee()).thenReturn(owner);
        return r;
    }

    @Test
    void nonManagerIsForbidden() {
        AuthenticatedEmployee employee = new AuthenticatedEmployee(1L, "e@x", "E", "h", true,
                EnumSet.of(RoleName.EMPLOYEE));
        assertThatThrownBy(() -> service.decide(employee, 5L, Decision.APPROVED, null))
                .isInstanceOf(ForbiddenOperationException.class);
        verifyNoInteractions(requestRepository);
    }

    @Test
    void missingRequestIsNotFound() {
        when(requestRepository.findDetailedById(5L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.decide(managerPrincipal, 5L, Decision.APPROVED, null))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void ownerCannotDecideOwnRequest() {
        EmployeeRequest r = request(10L, 10L, RequestStatus.PENDING);
        when(requestRepository.findDetailedById(5L)).thenReturn(Optional.of(r));
        assertThatThrownBy(() -> service.decide(managerPrincipal, 5L, Decision.APPROVED, null))
                .isInstanceOf(ForbiddenOperationException.class).hasMessageContaining("own request");
    }

    @Test
    void onlyAssignedApproverMayDecide() {
        EmployeeRequest r = request(1L, 99L, RequestStatus.PENDING);
        when(requestRepository.findDetailedById(5L)).thenReturn(Optional.of(r));
        assertThatThrownBy(() -> service.decide(managerPrincipal, 5L, Decision.REJECTED, null))
                .isInstanceOf(ForbiddenOperationException.class).hasMessageContaining("assigned approver");
        verify(requestRepository, never()).decide(anyLong(), anyLong(), any(), any());
    }

    @Test
    void finalRequestsCannotBeDecidedAgain() {
        EmployeeRequest r = request(1L, 10L, RequestStatus.APPROVED);
        when(requestRepository.findDetailedById(5L)).thenReturn(Optional.of(r));
        assertThatThrownBy(() -> service.decide(managerPrincipal, 5L, Decision.REJECTED, null))
                .isInstanceOf(ConflictException.class);
        verify(requestRepository, never()).decide(anyLong(), anyLong(), any(), any());
    }

    @Test
    void zeroUpdatedRowsMeansConcurrentDecision() {
        EmployeeRequest r = request(1L, 10L, RequestStatus.PENDING);
        when(r.getRequestType()).thenReturn(mock(com.example.employeeplatform.request.entity.RequestType.class));
        when(requestRepository.findDetailedById(5L)).thenReturn(Optional.of(r));
        when(requestRepository.decide(any(), any(), any(), any())).thenReturn(0);
        assertThatThrownBy(() -> service.decide(managerPrincipal, 5L, Decision.APPROVED, null))
                .isInstanceOf(ConflictException.class);
        verify(historyRepository, never()).save(any());
        verifyNoInteractions(auditService, outboxService);
    }
}
