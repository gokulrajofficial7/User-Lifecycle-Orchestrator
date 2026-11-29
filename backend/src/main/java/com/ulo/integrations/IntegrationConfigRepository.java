package com.ulo.integrations;

import com.ulo.policies.PolicyApp;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface IntegrationConfigRepository extends JpaRepository<IntegrationConfig, Long> {
    Optional<IntegrationConfig> findBySystemName(PolicyApp systemName);

    List<IntegrationConfig> findAllByOrderBySystemNameAsc();
}
