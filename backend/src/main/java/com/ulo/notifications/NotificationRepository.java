package com.ulo.notifications;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findTop30ByRecipientUserIdOrderByCreatedAtDesc(Long recipientUserId);

    long countByRecipientUserIdAndReadFalse(Long recipientUserId);

    Optional<Notification> findByIdAndRecipientUserId(Long id, Long recipientUserId);

    boolean existsByRecipientUserIdAndDedupeKey(Long recipientUserId, String dedupeKey);

    @Modifying
    @Query("UPDATE Notification n SET n.read = true, n.readAt = :readAt WHERE n.recipientUserId = :userId AND n.read = false")
    int markAllReadByRecipientUserId(@Param("userId") Long userId, @Param("readAt") Instant readAt);

    @Modifying
    @Query("UPDATE Notification n SET n.read = true, n.readAt = :readAt WHERE n.recipientUserId = :userId AND n.id IN :ids AND n.read = false")
    int markReadByRecipientUserIdAndIds(
            @Param("userId") Long userId,
            @Param("ids") List<Long> ids,
            @Param("readAt") Instant readAt
    );
}
