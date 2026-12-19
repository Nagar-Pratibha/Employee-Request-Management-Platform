package com.example.employeeplatform.employee.controller;

import com.example.employeeplatform.common.PageResponse;
import com.example.employeeplatform.employee.dto.EmployeeDtos.ChangeManagerRequest;
import com.example.employeeplatform.employee.dto.EmployeeDtos.ChangeRolesRequest;
import com.example.employeeplatform.employee.dto.EmployeeDtos.ChangeStatusRequest;
import com.example.employeeplatform.employee.dto.EmployeeDtos.CreateEmployeeRequest;
import com.example.employeeplatform.employee.dto.EmployeeDtos.EmployeeProfileDto;
import com.example.employeeplatform.employee.service.EmployeeAdminService;
import com.example.employeeplatform.security.AuthenticatedEmployee;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Employee and hierarchy administration. Restricted to ADMIN in {@code SecurityConfig}. */
@RestController
@RequestMapping("/api/admin/employees")
public class AdminEmployeeController {

    private final EmployeeAdminService adminService;

    public AdminEmployeeController(EmployeeAdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping
    public PageResponse<EmployeeProfileDto> list(@RequestParam(defaultValue = "") String search,
                                                 @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        return adminService.list(search, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EmployeeProfileDto create(@AuthenticationPrincipal AuthenticatedEmployee me,
                                     @Valid @RequestBody CreateEmployeeRequest body) {
        return adminService.create(me.id(), body);
    }

    @PutMapping("/{id}/manager")
    public EmployeeProfileDto changeManager(@AuthenticationPrincipal AuthenticatedEmployee me,
                                            @PathVariable Long id,
                                            @RequestBody ChangeManagerRequest body) {
        return adminService.changeManager(me.id(), id, body.managerId());
    }

    @PutMapping("/{id}/roles")
    public EmployeeProfileDto changeRoles(@AuthenticationPrincipal AuthenticatedEmployee me,
                                          @PathVariable Long id,
                                          @Valid @RequestBody ChangeRolesRequest body) {
        return adminService.changeRoles(me.id(), id, body.roles());
    }

    @PutMapping("/{id}/status")
    public EmployeeProfileDto changeStatus(@AuthenticationPrincipal AuthenticatedEmployee me,
                                           @PathVariable Long id,
                                           @Valid @RequestBody ChangeStatusRequest body) {
        return adminService.changeStatus(me.id(), id, body.active());
    }
}
