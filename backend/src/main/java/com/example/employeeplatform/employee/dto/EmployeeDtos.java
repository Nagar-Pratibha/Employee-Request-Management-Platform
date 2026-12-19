package com.example.employeeplatform.employee.dto;

import com.example.employeeplatform.employee.entity.Employee;
import com.example.employeeplatform.employee.entity.Role;
import com.example.employeeplatform.employee.entity.RoleName;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/** Employee-module request and response DTOs. */
public final class EmployeeDtos {

    private EmployeeDtos() {
    }

    /** Minimal, non-sensitive employee reference. */
    public record EmployeeSummaryDto(Long id, String employeeCode, String name, String email) {
        public static EmployeeSummaryDto of(Employee e) {
            return e == null ? null
                    : new EmployeeSummaryDto(e.getId(), e.getEmployeeCode(), e.getName(), e.getEmail());
        }
    }

    public record EmployeeProfileDto(
            Long id,
            String employeeCode,
            String name,
            String email,
            boolean active,
            List<String> roles,
            EmployeeSummaryDto manager,
            Instant createdAt) {

        public static EmployeeProfileDto of(Employee e) {
            return new EmployeeProfileDto(e.getId(), e.getEmployeeCode(), e.getName(), e.getEmail(),
                    e.isActive(),
                    e.getRoles().stream().map(Role::getName).map(Enum::name).sorted().toList(),
                    EmployeeSummaryDto.of(e.getManager()),
                    e.getCreatedAt());
        }
    }

    /** The caller's reporting line: manager, peers sharing that manager, and direct reports. */
    public record TeamDto(
            EmployeeSummaryDto manager,
            List<EmployeeSummaryDto> peers,
            List<EmployeeSummaryDto> directReports) {
    }

    public record CreateEmployeeRequest(
            @NotBlank @Size(max = 50) @Pattern(regexp = "[A-Za-z0-9_-]+",
                    message = "may contain only letters, digits, '-' and '_'") String employeeCode,
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 8, max = 100) String password,
            Long managerId,
            @NotEmpty Set<RoleName> roles) {
    }

    public record ChangeManagerRequest(Long managerId) {
    }

    public record ChangeRolesRequest(@NotEmpty Set<RoleName> roles) {
    }

    public record ChangeStatusRequest(@NotNull Boolean active) {
    }
}
