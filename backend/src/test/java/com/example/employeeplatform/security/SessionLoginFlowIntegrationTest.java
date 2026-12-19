package com.example.employeeplatform.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.employeeplatform.support.OrgFixture;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Real browser-style flow: CSRF cookie, login, session, logout, with no test shortcuts.
 * Runs in a fresh context because Spring Security's {@code csrf()} test post-processor (used by
 * other tests) permanently replaces the CSRF repository of a shared context with one that
 * does not write cookies.
 */
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class SessionLoginFlowIntegrationTest extends OrgFixture {

    @Test
    @DisplayName("Login with session cookie, CSRF cookie round-trip, /me, logout")
    void loginFlow() throws Exception {
        MvcResult csrfResult = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        // The repository writes a raw Set-Cookie header, which MockMvc does not parse into cookies.
        String setCookie = csrfResult.getResponse().getHeaders("Set-Cookie").stream()
                .filter(h -> h.startsWith("XSRF-TOKEN=")).findFirst().orElse(null);
        assertThat(setCookie).isNotNull();
        Cookie xsrf = new Cookie("XSRF-TOKEN", setCookie.substring("XSRF-TOKEN=".length()).split(";")[0]);

        MvcResult login = mvc.perform(post("/api/auth/login")
                        .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", employeeA.getEmail(), "password", PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(employeeA.getId()))
                .andExpect(jsonPath("$.roles[0]").value("EMPLOYEE"))
                .andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        assertThat(session).isNotNull();

        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(employeeA.getEmail()));
        mvc.perform(get("/api/employees/me").session(session))
                .andExpect(jsonPath("$.manager.id").value(manager.getId()));

        mvc.perform(post("/api/auth/logout").session(session)
                        .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());
    }
}
