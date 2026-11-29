package com.ulo.audit;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    @Query(value = "SELECT * FROM audit_logs ORDER BY seq DESC LIMIT 1 FOR UPDATE", nativeQuery = true)
    Optional<AuditLog> findLatestForUpdate();

    List<AuditLog> findAllByOrderBySeqAsc();
}
