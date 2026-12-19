package com.example.employeeplatform.employee.repository;

import com.example.employeeplatform.employee.entity.Role;
import com.example.employeeplatform.employee.entity.RoleName;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleRepository extends JpaRepository<Role, Long> {

    Optional<Role> findByName(RoleName name);

    List<Role> findByNameIn(Collection<RoleName> names);
}
