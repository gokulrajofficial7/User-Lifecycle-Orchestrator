package com.ulo.provisioning;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProvisioningTaskRefRepository extends JpaRepository<ProvisioningTaskRef, Long> {
    boolean existsByEmployeeId(Long employeeId);
}
