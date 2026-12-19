package com.example.employeeplatform.employee.repository;

import com.example.employeeplatform.employee.entity.Employee;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    @EntityGraph(attributePaths = {"roles"})
    Optional<Employee> findByEmailIgnoreCase(String email);

    @EntityGraph(attributePaths = {"roles", "manager"})
    @Query("select e from Employee e where e.id = :id")
    Optional<Employee> findWithDetailsById(@Param("id") Long id);

    List<Employee> findByManagerIdAndActiveTrueOrderByNameAsc(Long managerId);

    @Query("""
            select e from Employee e
            where e.manager.id = :managerId and e.id <> :excludeId and e.active = true
            order by e.name asc
            """)
    List<Employee> findPeers(@Param("managerId") Long managerId, @Param("excludeId") Long excludeId);

    @EntityGraph(attributePaths = {"roles", "manager"})
    @Query(value = """
            select e from Employee e
            where (:search = '' or lower(e.name) like concat('%', :search, '%')
                   or lower(e.email) like concat('%', :search, '%')
                   or lower(e.employeeCode) like concat('%', :search, '%'))
            """,
            countQuery = """
            select count(e) from Employee e
            where (:search = '' or lower(e.name) like concat('%', :search, '%')
                   or lower(e.email) like concat('%', :search, '%')
                   or lower(e.employeeCode) like concat('%', :search, '%'))
            """)
    Page<Employee> search(@Param("search") String search, Pageable pageable);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmployeeCodeIgnoreCase(String employeeCode);

    /** Returns the manager_id of the given employee (null when top of hierarchy). */
    @Query("select e.manager.id from Employee e where e.id = :id")
    Optional<Long> findManagerIdOf(@Param("id") Long id);
}
