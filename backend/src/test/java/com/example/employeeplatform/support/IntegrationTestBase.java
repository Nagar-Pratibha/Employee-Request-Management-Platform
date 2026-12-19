package com.example.employeeplatform.support;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.example.employeeplatform.employee.entity.Employee;
import com.example.employeeplatform.employee.entity.RoleName;
import com.example.employeeplatform.employee.repository.EmployeeRepository;
import com.example.employeeplatform.employee.repository.RoleRepository;
import com.example.employeeplatform.security.AuthenticatedEmployee;
import com.example.employeeplatform.security.EmployeeUserDetailsService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.EnumSet;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Integration tests run against a real PostgreSQL (embedded binaries, no Docker required), with
 * the production Flyway migrations, so constraints, triggers and JSONB behave exactly as in
 * production.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestNotificationChannel.Config.class)
public abstract class IntegrationTestBase {

    public static final String PASSWORD = "Secret@123";

    private static final EmbeddedPostgres POSTGRES = startPostgres();

    private static EmbeddedPostgres startPostgres() {
        try {
            return EmbeddedPostgres.builder().start();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not start embedded PostgreSQL", e);
        }
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
    }

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected EmployeeRepository employeeRepository;
    @Autowired protected RoleRepository roleRepository;
    @Autowired protected PasswordEncoder passwordEncoder;
    @Autowired protected EmployeeUserDetailsService userDetailsService;
    @Autowired protected TransactionTemplate tx;

    @BeforeEach
    void cleanDatabase() {
        // TRUNCATE bypasses the row-level append-only triggers; reference data is preserved.
        jdbc.execute("""
                TRUNCATE notification_outbox, notifications, audit_logs, approval_history,
                         employee_requests, employee_roles, employees RESTART IDENTITY CASCADE
                """);
        TestNotificationChannel.reset();
    }

    // ---------------------------------------------------------------- fixtures

    protected Employee employee(String code, String name, Employee manager, RoleName... extraRoles) {
        return tx.execute(status -> {
            Employee e = new Employee(code, name, code.toLowerCase() + "@example.com");
            e.setManager(manager == null ? null : employeeRepository.getReferenceById(manager.getId()));
            e.setPasswordHash(passwordEncoder.encode(PASSWORD));
            e.getRoles().addAll(roleRepository.findByNameIn(EnumSet.of(RoleName.EMPLOYEE, extraRoles)));
            return employeeRepository.save(e);
        });
    }

    protected Employee manager(String code, String name, Employee manager) {
        return employee(code, name, manager, RoleName.MANAGER);
    }

    protected AuthenticatedEmployee principal(Employee e) {
        return (AuthenticatedEmployee) userDetailsService.loadUserByUsername(e.getEmail());
    }

    protected Long typeId(String code) {
        return jdbc.queryForObject("select id from request_types where code = ?", Long.class, code);
    }

    // ---------------------------------------------------------------- http helpers

    protected MockHttpServletRequestBuilder as(Employee e, MockHttpServletRequestBuilder builder) {
        return builder.with(user(principal(e))).with(csrf()).contentType(MediaType.APPLICATION_JSON);
    }

    protected String body(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    protected JsonNode read(MvcResult result) {
        try {
            return json.readTree(result.getResponse().getContentAsString());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
