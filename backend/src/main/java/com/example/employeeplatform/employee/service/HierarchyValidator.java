package com.example.employeeplatform.employee.service;

import com.example.employeeplatform.common.Exceptions.BusinessValidationException;
import com.example.employeeplatform.employee.repository.EmployeeRepository;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Prevents circular reporting relationships (design doc 5.1, 15.6). */
@Component
public class HierarchyValidator {

    private final EmployeeRepository employeeRepository;

    public HierarchyValidator(EmployeeRepository employeeRepository) {
        this.employeeRepository = employeeRepository;
    }

    /**
     * Walks up the chain from the proposed manager. If the employee appears anywhere in that
     * chain, assigning the manager would create a cycle.
     */
    public void assertNoCycle(Long employeeId, Long proposedManagerId) {
        if (proposedManagerId == null) {
            return;
        }
        if (Objects.equals(employeeId, proposedManagerId)) {
            throw new BusinessValidationException("An employee cannot be their own manager.");
        }
        Set<Long> visited = new HashSet<>();
        Long current = proposedManagerId;
        while (current != null) {
            if (Objects.equals(current, employeeId)) {
                throw new BusinessValidationException(
                        "This change would create a circular reporting relationship.");
            }
            if (!visited.add(current)) {
                // Existing data already contains a loop; refuse to extend it.
                throw new BusinessValidationException("The reporting hierarchy contains a cycle.");
            }
            current = employeeRepository.findManagerIdOf(current).orElse(null);
        }
    }
}
