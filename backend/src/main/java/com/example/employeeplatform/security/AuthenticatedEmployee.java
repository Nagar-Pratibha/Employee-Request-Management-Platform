package com.example.employeeplatform.security;

import com.example.employeeplatform.employee.entity.Employee;
import com.example.employeeplatform.employee.entity.Role;
import com.example.employeeplatform.employee.entity.RoleName;
import java.io.Serial;
import java.io.Serializable;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Security principal. The employee id used by every service call is always taken from here,
 * never from request payloads (design doc 15.3 / 15.4).
 */
public final class AuthenticatedEmployee implements UserDetails, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Long id;
    private final String email;
    private final String name;
    private final String passwordHash;
    private final boolean active;
    private final Set<RoleName> roles;

    public AuthenticatedEmployee(Long id, String email, String name, String passwordHash,
                                 boolean active, Set<RoleName> roles) {
        this.id = id;
        this.email = email;
        this.name = name;
        this.passwordHash = passwordHash;
        this.active = active;
        this.roles = roles.isEmpty() ? EnumSet.noneOf(RoleName.class) : EnumSet.copyOf(roles);
    }

    public static AuthenticatedEmployee from(Employee e) {
        Set<RoleName> roles = e.getRoles().stream().map(Role::getName).collect(Collectors.toSet());
        return new AuthenticatedEmployee(e.getId(), e.getEmail(), e.getName(), e.getPasswordHash(),
                e.isActive(), roles);
    }

    public Long id() {
        return id;
    }

    public String name() {
        return name;
    }

    public String email() {
        return email;
    }

    public Set<RoleName> roles() {
        return EnumSet.copyOf(roles.isEmpty() ? EnumSet.noneOf(RoleName.class) : roles);
    }

    public boolean hasRole(RoleName role) {
        return roles.contains(role);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return roles.stream().map(r -> new SimpleGrantedAuthority("ROLE_" + r.name())).toList();
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isEnabled() {
        return active && passwordHash != null;
    }

    @Override
    public String toString() {
        return "AuthenticatedEmployee[id=" + id + ", email=" + email + "]";
    }
}
