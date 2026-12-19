package com.example.employeeplatform.employee;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.example.employeeplatform.common.Exceptions.BusinessValidationException;
import com.example.employeeplatform.employee.repository.EmployeeRepository;
import com.example.employeeplatform.employee.service.HierarchyValidator;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class HierarchyValidatorTest {

    @Mock
    private EmployeeRepository repository;

    @InjectMocks
    private HierarchyValidator validator;

    @Test
    void allowsTopLevelAndNullManager() {
        assertThatCode(() -> validator.assertNoCycle(1L, null)).doesNotThrowAnyException();
    }

    @Test
    void rejectsSelfManagement() {
        assertThatThrownBy(() -> validator.assertNoCycle(1L, 1L))
                .isInstanceOf(BusinessValidationException.class)
                .hasMessageContaining("own manager");
    }

    @Test
    void acceptsValidChain() {
        // 1 -> 2 -> 3 -> (none); employee 4 gets manager 1
        when(repository.findManagerIdOf(1L)).thenReturn(Optional.of(2L));
        when(repository.findManagerIdOf(2L)).thenReturn(Optional.of(3L));
        when(repository.findManagerIdOf(3L)).thenReturn(Optional.empty());
        assertThatCode(() -> validator.assertNoCycle(4L, 1L)).doesNotThrowAnyException();
    }

    @Test
    void rejectsIndirectCycle() {
        // A(1) <- B(2) <- C(3): making A report to C creates a loop
        when(repository.findManagerIdOf(3L)).thenReturn(Optional.of(2L));
        when(repository.findManagerIdOf(2L)).thenReturn(Optional.of(1L));
        assertThatThrownBy(() -> validator.assertNoCycle(1L, 3L))
                .isInstanceOf(BusinessValidationException.class)
                .hasMessageContaining("circular");
    }

    @Test
    void detectsPreExistingLoop() {
        when(repository.findManagerIdOf(5L)).thenReturn(Optional.of(6L));
        when(repository.findManagerIdOf(6L)).thenReturn(Optional.of(5L));
        assertThatThrownBy(() -> validator.assertNoCycle(1L, 5L))
                .isInstanceOf(BusinessValidationException.class);
    }
}
