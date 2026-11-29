package com.ulo.residue;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ResidueFindingRefRepository extends JpaRepository<ResidueFindingRef, Long> {
    boolean existsByEmployeeId(Long employeeId);
}
