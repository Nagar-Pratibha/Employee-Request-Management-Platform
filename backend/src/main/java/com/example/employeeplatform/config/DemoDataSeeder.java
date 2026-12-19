package com.example.employeeplatform.config;

import com.example.employeeplatform.employee.entity.Employee;
import com.example.employeeplatform.employee.entity.RoleName;
import com.example.employeeplatform.employee.repository.EmployeeRepository;
import com.example.employeeplatform.employee.repository.RoleRepository;
import java.util.EnumSet;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds a demo organisation when the {@code demo} profile is active and the employees table is
 * empty. Never enable this profile in production.
 *
 * <pre>
 * Diana Director (MANAGER)
 *  └─ Sam Senior   (MANAGER)
 *      └─ Mia Manager (MANAGER)
 *          ├─ Alice Employee
 *          └─ Bob Employee
 * Hana HR      (HR)      reports to Diana
 * Adam Admin   (ADMIN)   no manager
 * </pre>
 */
@Component
@Profile("demo")
public class DemoDataSeeder implements ApplicationRunner {

    public static final String DEMO_PASSWORD = "REDACTED_DEMO_PASSWORD";

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final EmployeeRepository employeeRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    public DemoDataSeeder(EmployeeRepository employeeRepository, RoleRepository roleRepository,
                          PasswordEncoder passwordEncoder) {
        this.employeeRepository = employeeRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (employeeRepository.count() > 0) {
            return;
        }
        String hash = passwordEncoder.encode(DEMO_PASSWORD);
        Employee diana = create("EMP001", "Diana Director", "diana.director@example.com", null, hash,
                RoleName.MANAGER);
        Employee sam = create("EMP002", "Sam Senior", "sam.senior@example.com", diana, hash, RoleName.MANAGER);
        Employee mia = create("EMP003", "Mia Manager", "mia.manager@example.com", sam, hash, RoleName.MANAGER);
        create("EMP004", "Alice Employee", "alice.employee@example.com", mia, hash);
        create("EMP005", "Bob Employee", "bob.employee@example.com", mia, hash);
        create("EMP006", "Hana HR", "hana.hr@example.com", diana, hash, RoleName.HR);
        create("EMP007", "Adam Admin", "adam.admin@example.com", null, hash, RoleName.ADMIN);
        log.warn("Demo data seeded. All demo accounts use the password '{}'. Do not use in production.",
                DEMO_PASSWORD);
    }

    private Employee create(String code, String name, String email, Employee manager, String hash,
                            RoleName... extraRoles) {
        Employee e = new Employee(code, name, email);
        e.setManager(manager);
        e.setPasswordHash(hash);
        Set<RoleName> roles = EnumSet.of(RoleName.EMPLOYEE, extraRoles);
        e.getRoles().addAll(roleRepository.findByNameIn(roles));
        return employeeRepository.save(e);
    }
}
