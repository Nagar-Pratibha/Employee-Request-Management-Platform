package com.example.employeeplatform.employee.service;

import com.example.employeeplatform.common.Exceptions.NotFoundException;
import com.example.employeeplatform.employee.dto.EmployeeDtos.EmployeeProfileDto;
import com.example.employeeplatform.employee.dto.EmployeeDtos.EmployeeSummaryDto;
import com.example.employeeplatform.employee.dto.EmployeeDtos.TeamDto;
import com.example.employeeplatform.employee.entity.Employee;
import com.example.employeeplatform.employee.repository.EmployeeRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class EmployeeService {

    private final EmployeeRepository employeeRepository;

    public EmployeeService(EmployeeRepository employeeRepository) {
        this.employeeRepository = employeeRepository;
    }

    public EmployeeProfileDto getProfile(Long employeeId) {
        return EmployeeProfileDto.of(load(employeeId));
    }

    public TeamDto getTeam(Long employeeId) {
        Employee me = load(employeeId);
        Employee manager = me.getManager();
        List<EmployeeSummaryDto> peers = manager == null ? List.of()
                : employeeRepository.findPeers(manager.getId(), me.getId()).stream()
                    .map(EmployeeSummaryDto::of).toList();
        List<EmployeeSummaryDto> reports = employeeRepository
                .findByManagerIdAndActiveTrueOrderByNameAsc(me.getId()).stream()
                .map(EmployeeSummaryDto::of).toList();
        return new TeamDto(EmployeeSummaryDto.of(manager), peers, reports);
    }

    private Employee load(Long id) {
        return employeeRepository.findWithDetailsById(id)
                .orElseThrow(() -> new NotFoundException("Employee not found."));
    }
}
