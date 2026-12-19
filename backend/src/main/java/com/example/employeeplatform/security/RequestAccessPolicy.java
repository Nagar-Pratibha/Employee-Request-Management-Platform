package com.example.employeeplatform.security;

import com.example.employeeplatform.config.AppProperties;
import com.example.employeeplatform.employee.entity.RoleName;
import com.example.employeeplatform.request.entity.EmployeeRequest;
import java.util.EnumSet;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Field-level privacy rules (design doc 2.4 / 9). Private details (reason, manager comments,
 * history) are visible to the request owner, the assigned approver, and roles explicitly
 * authorized by company policy ({@code app.access.private-detail-roles}, default HR).
 */
@Component
public class RequestAccessPolicy {

    private final Set<RoleName> privilegedRoles;

    public RequestAccessPolicy(AppProperties properties) {
        Set<RoleName> roles = EnumSet.noneOf(RoleName.class);
        for (String r : properties.access().privateDetailRoles()) {
            if (r != null && !r.isBlank()) {
                roles.add(RoleName.valueOf(r.trim().toUpperCase()));
            }
        }
        this.privilegedRoles = roles;
    }

    public boolean canViewPrivateDetails(EmployeeRequest request, AuthenticatedEmployee actor) {
        return request.isOwnedBy(actor.id())
                || request.isAssignedTo(actor.id())
                || hasPrivilegedRole(actor);
    }

    public boolean hasPrivilegedRole(AuthenticatedEmployee actor) {
        return privilegedRoles.stream().anyMatch(actor::hasRole);
    }
}
