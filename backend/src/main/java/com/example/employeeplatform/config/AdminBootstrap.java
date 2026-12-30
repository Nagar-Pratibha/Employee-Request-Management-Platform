package com.example.employeeplatform.config;

import com.example.employeeplatform.audit.entity.AuditAction;
import com.example.employeeplatform.audit.entity.AuditLog;
import com.example.employeeplatform.audit.service.AuditService;
import com.example.employeeplatform.employee.entity.Employee;
import com.example.employeeplatform.employee.entity.RoleName;
import com.example.employeeplatform.employee.repository.EmployeeRepository;
import com.example.employeeplatform.employee.repository.RoleRepository;
import java.util.EnumSet;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the first ADMIN account on a fresh production database, so the organisation can then
 * be set up through the admin screens. Runs only when the employees table is empty and both
 * {@code BOOTSTRAP_ADMIN_EMAIL} and {@code BOOTSTRAP_ADMIN_PASSWORD} are set; it never changes
 * existing data. Remove the variables after the first start and change the password.
 */
@Component
@Profile("!demo")
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final EmployeeRepository employeeRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final String email;
    private final String password;
    private final String name;
    private final String employeeCode;

    public AdminBootstrap(EmployeeRepository employeeRepository, RoleRepository roleRepository,
                          PasswordEncoder passwordEncoder, AuditService auditService,
                          @Value("${app.bootstrap.admin-email:}") String email,
                          @Value("${app.bootstrap.admin-password:}") String password,
                          @Value("${app.bootstrap.admin-name:Administrator}") String name,
                          @Value("${app.bootstrap.admin-employee-code:ADMIN001}") String employeeCode) {
        this.employeeRepository = employeeRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.email = email.trim();
        this.password = password;
        this.name = name.trim();
        this.employeeCode = employeeCode.trim();
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (employeeRepository.count() > 0) {
            return;
        }
        if (email.isEmpty() || password.isEmpty()) {
            log.warn("No employees exist yet. Set BOOTSTRAP_ADMIN_EMAIL and BOOTSTRAP_ADMIN_PASSWORD "
                    + "to create the first administrator account.");
            return;
        }
        if (password.length() < 12) {
            throw new IllegalStateException("BOOTSTRAP_ADMIN_PASSWORD must be at least 12 characters.");
        }
        Employee admin = new Employee(employeeCode, name, email);
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.getRoles().addAll(roleRepository.findByNameIn(EnumSet.of(RoleName.EMPLOYEE, RoleName.ADMIN)));
        admin = employeeRepository.save(admin);
        auditService.record(null, AuditAction.EMPLOYEE_CREATED, AuditLog.ENTITY_EMPLOYEE, admin.getId(),
                Map.of("source", "bootstrap", "roles", "EMPLOYEE,ADMIN"));
        log.info("Bootstrap administrator account created (id {}).", admin.getId());
    }
}
