package com.example.employeeplatform.employee.service;

import com.example.employeeplatform.audit.entity.AuditAction;
import com.example.employeeplatform.audit.entity.AuditLog;
import com.example.employeeplatform.audit.service.AuditService;
import com.example.employeeplatform.common.Exceptions.BusinessValidationException;
import com.example.employeeplatform.common.Exceptions.ConflictException;
import com.example.employeeplatform.common.Exceptions.NotFoundException;
import com.example.employeeplatform.common.PageResponse;
import com.example.employeeplatform.employee.dto.EmployeeDtos.CreateEmployeeRequest;
import com.example.employeeplatform.employee.dto.EmployeeDtos.EmployeeProfileDto;
import com.example.employeeplatform.employee.entity.Employee;
import com.example.employeeplatform.employee.entity.Role;
import com.example.employeeplatform.employee.entity.RoleName;
import com.example.employeeplatform.employee.repository.EmployeeRepository;
import com.example.employeeplatform.employee.repository.RoleRepository;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administrative maintenance of employees and the reporting hierarchy.
 *
 * <p>Changing a manager never touches existing requests: their {@code assigned_approver_id}
 * was fixed at submission time (design doc 2.1 / 5.5). Only new requests use the new manager.
 */
@Service
public class EmployeeAdminService {

    private final EmployeeRepository employeeRepository;
    private final RoleRepository roleRepository;
    private final HierarchyValidator hierarchyValidator;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public EmployeeAdminService(EmployeeRepository employeeRepository, RoleRepository roleRepository,
                                HierarchyValidator hierarchyValidator, PasswordEncoder passwordEncoder,
                                AuditService auditService) {
        this.employeeRepository = employeeRepository;
        this.roleRepository = roleRepository;
        this.hierarchyValidator = hierarchyValidator;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<EmployeeProfileDto> list(String search, int page, int size) {
        String term = search == null ? "" : search.trim().toLowerCase();
        return PageResponse.of(
                employeeRepository.search(term, PageResponse.pageable(page, size, Sort.by("name"))),
                EmployeeProfileDto::of);
    }

    @Transactional
    public EmployeeProfileDto create(Long actorId, CreateEmployeeRequest body) {
        if (employeeRepository.existsByEmailIgnoreCase(body.email().trim())) {
            throw new ConflictException("An employee with this email already exists.");
        }
        if (employeeRepository.existsByEmployeeCodeIgnoreCase(body.employeeCode().trim())) {
            throw new ConflictException("An employee with this employee code already exists.");
        }
        Employee manager = body.managerId() == null ? null : loadManagerCandidate(body.managerId());

        Employee e = new Employee(body.employeeCode().trim(), body.name().trim(),
                body.email().trim().toLowerCase());
        e.setPasswordHash(passwordEncoder.encode(body.password()));
        e.setManager(manager);
        e.getRoles().addAll(resolveRoles(body.roles()));
        employeeRepository.save(e);

        Map<String, Object> meta = new HashMap<>();
        meta.put("employeeCode", e.getEmployeeCode());
        meta.put("managerId", manager == null ? null : manager.getId());
        meta.put("roles", sortedNames(body.roles()));
        auditService.record(actorId, AuditAction.EMPLOYEE_CREATED, AuditLog.ENTITY_EMPLOYEE, e.getId(), meta);
        return EmployeeProfileDto.of(e);
    }

    @Transactional
    public EmployeeProfileDto changeManager(Long actorId, Long employeeId, Long newManagerId) {
        Employee employee = load(employeeId);
        Long oldManagerId = employee.getManager() == null ? null : employee.getManager().getId();
        if (Objects.equals(oldManagerId, newManagerId)) {
            return EmployeeProfileDto.of(employee);
        }
        hierarchyValidator.assertNoCycle(employeeId, newManagerId);
        Employee newManager = newManagerId == null ? null : loadManagerCandidate(newManagerId);
        employee.setManager(newManager);

        Map<String, Object> meta = new HashMap<>();
        meta.put("oldManagerId", oldManagerId);
        meta.put("newManagerId", newManagerId);
        auditService.record(actorId, AuditAction.EMPLOYEE_MANAGER_CHANGED, AuditLog.ENTITY_EMPLOYEE,
                employeeId, meta);
        return EmployeeProfileDto.of(employee);
    }

    @Transactional
    public EmployeeProfileDto changeRoles(Long actorId, Long employeeId, Set<RoleName> roles) {
        Employee employee = load(employeeId);
        if (Objects.equals(actorId, employeeId) && !roles.contains(RoleName.ADMIN)) {
            throw new BusinessValidationException("You cannot remove your own ADMIN role.");
        }
        List<String> before = employee.getRoles().stream().map(r -> r.getName().name()).sorted().toList();
        employee.getRoles().clear();
        employee.getRoles().addAll(resolveRoles(roles));

        auditService.record(actorId, AuditAction.EMPLOYEE_ROLES_CHANGED, AuditLog.ENTITY_EMPLOYEE, employeeId,
                Map.of("before", before, "after", sortedNames(roles)));
        return EmployeeProfileDto.of(employee);
    }

    @Transactional
    public EmployeeProfileDto changeStatus(Long actorId, Long employeeId, boolean active) {
        Employee employee = load(employeeId);
        if (Objects.equals(actorId, employeeId) && !active) {
            throw new BusinessValidationException("You cannot deactivate your own account.");
        }
        if (employee.isActive() != active) {
            employee.setActive(active);
            auditService.record(actorId, AuditAction.EMPLOYEE_STATUS_CHANGED, AuditLog.ENTITY_EMPLOYEE,
                    employeeId, Map.of("active", active));
        }
        return EmployeeProfileDto.of(employee);
    }

    private Employee loadManagerCandidate(Long managerId) {
        Employee manager = employeeRepository.findWithDetailsById(managerId)
                .orElseThrow(() -> new BusinessValidationException("Selected manager does not exist."));
        if (!manager.isActive()) {
            throw new BusinessValidationException("Selected manager is not active.");
        }
        if (!manager.hasRole(RoleName.MANAGER)) {
            throw new BusinessValidationException("Selected manager does not hold the MANAGER role.");
        }
        return manager;
    }

    private Set<Role> resolveRoles(Set<RoleName> names) {
        EnumSet<RoleName> wanted = EnumSet.copyOf(names);
        wanted.add(RoleName.EMPLOYEE); // every account is at least an employee
        return Set.copyOf(roleRepository.findByNameIn(wanted));
    }

    private static List<String> sortedNames(Set<RoleName> roles) {
        return roles.stream().map(Enum::name).sorted().toList();
    }

    private Employee load(Long id) {
        return employeeRepository.findWithDetailsById(id)
                .orElseThrow(() -> new NotFoundException("Employee not found."));
    }
}
