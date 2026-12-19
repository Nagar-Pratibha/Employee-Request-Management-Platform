package com.example.employeeplatform.employee.controller;

import com.example.employeeplatform.employee.dto.EmployeeDtos.EmployeeProfileDto;
import com.example.employeeplatform.employee.dto.EmployeeDtos.TeamDto;
import com.example.employeeplatform.employee.service.EmployeeService;
import com.example.employeeplatform.security.AuthenticatedEmployee;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/employees")
public class EmployeeController {

    private final EmployeeService employeeService;

    public EmployeeController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    @GetMapping("/me")
    public EmployeeProfileDto me(@AuthenticationPrincipal AuthenticatedEmployee me) {
        return employeeService.getProfile(me.id());
    }

    @GetMapping("/team")
    public TeamDto team(@AuthenticationPrincipal AuthenticatedEmployee me) {
        return employeeService.getTeam(me.id());
    }
}
