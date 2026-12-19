package com.example.employeeplatform.security;

import com.example.employeeplatform.employee.repository.EmployeeRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.Optional;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Re-reads the authenticated employee on every request so that deactivation and role changes
 * made by an administrator take effect immediately instead of when the session expires.
 */
@Component
public class SessionRevalidationFilter extends OncePerRequestFilter {

    private final EmployeeRepository employeeRepository;

    public SessionRevalidationFilter(EmployeeRepository employeeRepository) {
        this.employeeRepository = employeeRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        SecurityContext context = SecurityContextHolder.getContext();
        Authentication auth = context.getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedEmployee principal) {
            Optional<AuthenticatedEmployee> fresh = employeeRepository.findWithDetailsById(principal.id())
                    .map(AuthenticatedEmployee::from)
                    .filter(AuthenticatedEmployee::isEnabled);
            if (fresh.isEmpty()) {
                SecurityContextHolder.clearContext();
                HttpSession session = request.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
            } else {
                var refreshed = UsernamePasswordAuthenticationToken.authenticated(
                        fresh.get(), null, fresh.get().getAuthorities());
                refreshed.setDetails(auth.getDetails());
                SecurityContext newContext = SecurityContextHolder.createEmptyContext();
                newContext.setAuthentication(refreshed);
                SecurityContextHolder.setContext(newContext);
            }
        }
        chain.doFilter(request, response);
    }
}
