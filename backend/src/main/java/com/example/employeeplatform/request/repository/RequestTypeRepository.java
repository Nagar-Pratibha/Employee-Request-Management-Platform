package com.example.employeeplatform.request.repository;

import com.example.employeeplatform.request.entity.RequestType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RequestTypeRepository extends JpaRepository<RequestType, Long> {

    List<RequestType> findByActiveTrueOrderByIdAsc();

    Optional<RequestType> findByCodeIgnoreCase(String code);
}
