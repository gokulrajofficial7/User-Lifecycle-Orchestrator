package com.ulo.grants;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AccessGrantRefRepository extends JpaRepository<AccessGrantRef, Long> {
    boolean existsByEmployeeId(Long employeeId);
}
