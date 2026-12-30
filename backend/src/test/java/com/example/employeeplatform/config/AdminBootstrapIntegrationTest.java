package com.example.employeeplatform.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.employeeplatform.support.IntegrationTestBase;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

/** A fresh production database gets exactly one administrator from the bootstrap variables. */
@TestPropertySource(properties = {
        "app.bootstrap.admin-email=" + AdminBootstrapIntegrationTest.EMAIL,
        "app.bootstrap.admin-password=" + AdminBootstrapIntegrationTest.PASSWORD})
class AdminBootstrapIntegrationTest extends IntegrationTestBase {

    static final String EMAIL = "first.admin@example.com";
    static final String PASSWORD = "Bootstrap-Test@123";

    @Autowired
    private AdminBootstrap bootstrap;

    @Test
    @DisplayName("Creates a working ADMIN on an empty database, only once")
    void createsAdminOnce() throws Exception {
        bootstrap.run(null); // the base class truncated the tables
        bootstrap.run(null);

        assertThat(jdbc.queryForObject("select count(*) from employees", Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from audit_logs where action = 'EMPLOYEE_CREATED'",
                Long.class)).isEqualTo(1);
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", EMAIL, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles").value(org.hamcrest.Matchers.hasItem("ADMIN")));
    }

    @Test
    @DisplayName("Does nothing when employees already exist")
    void skipsWhenDataExists() {
        jdbc.update("insert into employees (employee_code, name, email) values ('E1', 'Existing', 'e1@example.com')");
        bootstrap.run(null);
        assertThat(jdbc.queryForObject("select count(*) from employees", Long.class)).isEqualTo(1);
    }
}
