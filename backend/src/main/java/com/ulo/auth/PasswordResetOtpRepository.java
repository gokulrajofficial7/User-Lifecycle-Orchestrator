package com.ulo.auth;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface PasswordResetOtpRepository extends JpaRepository<PasswordResetOtp, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT o FROM PasswordResetOtp o
            WHERE o.userId = :userId
              AND o.consumedAt IS NULL
              AND o.invalidatedAt IS NULL
            ORDER BY o.createdAt DESC, o.id DESC
            LIMIT 1
            """)
    Optional<PasswordResetOtp> findLatestActiveForUserForUpdate(@Param("userId") Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM PasswordResetOtp o WHERE o.resetTokenHash = :tokenHash")
    Optional<PasswordResetOtp> findByResetTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    @Modifying
    @Query("""
            UPDATE PasswordResetOtp o
            SET o.invalidatedAt = :now
            WHERE o.userId = :userId
              AND o.consumedAt IS NULL
              AND o.invalidatedAt IS NULL
            """)
    int invalidateOutstandingForUser(@Param("userId") Long userId, @Param("now") Instant now);
}
