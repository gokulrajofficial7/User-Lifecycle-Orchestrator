package com.ulo.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    @Query(value = "SELECT * FROM audit_logs ORDER BY seq DESC LIMIT 1 FOR UPDATE", nativeQuery = true)
    Optional<AuditLog> findLatestForUpdate();

    List<AuditLog> findAllByOrderBySeqAsc();

    @Query("""
            SELECT a FROM AuditLog a
            WHERE (:action IS NULL OR LOWER(a.action) = LOWER(:action))
              AND (:search IS NULL OR LOWER(a.actor) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(a.action) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(a.entityType) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(a.entityId) LIKE LOWER(CONCAT('%', :search, '%')))
            ORDER BY a.seq DESC
            """)
    Page<AuditLog> searchLogs(@Param("action") String action,
                              @Param("search") String search,
                              Pageable pageable);
}
