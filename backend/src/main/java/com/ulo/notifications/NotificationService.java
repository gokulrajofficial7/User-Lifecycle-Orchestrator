package com.ulo.notifications;

import com.ulo.common.exception.ResourceNotFoundException;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    public NotificationService(
            NotificationRepository notificationRepository,
            UserRepository userRepository
    ) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> listForUser(Long userId) {
        return notificationRepository.findTop30ByRecipientUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(NotificationResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return notificationRepository.countByRecipientUserIdAndReadFalse(userId);
    }

    @Transactional
    public NotificationResponse markAsRead(Long notificationId, Long userId) {
        Notification notification = notificationRepository.findByIdAndRecipientUserId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        if (!notification.isRead()) {
            notification.setRead(true);
            notification.setReadAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
            notification = notificationRepository.save(notification);
        }
        return NotificationResponse.from(notification);
    }

    @Transactional
    public BatchReadResult markAllAsRead(Long userId) {
        int updated = notificationRepository.markAllReadByRecipientUserId(
                userId,
                Instant.now().truncatedTo(ChronoUnit.MICROS)
        );
        return new BatchReadResult(updated, unreadCount(userId));
    }

    @Transactional
    public BatchReadResult markBatchAsRead(Long userId, List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return new BatchReadResult(0, unreadCount(userId));
        }
        List<Long> sanitized = ids.stream()
                .filter(id -> id != null && id > 0)
                .distinct()
                .toList();
        int updated = sanitized.isEmpty()
                ? 0
                : notificationRepository.markReadByRecipientUserIdAndIds(
                        userId,
                        sanitized,
                        Instant.now().truncatedTo(ChronoUnit.MICROS)
                );
        return new BatchReadResult(updated, unreadCount(userId));
    }

    public record BatchReadResult(int updated, long unreadCount) {
    }

    @Transactional
    public void notifyUser(
            Long recipientUserId,
            String notificationType,
            String title,
            String message,
            String entityType,
            Long entityId,
            String dedupeKey
    ) {
        if (recipientUserId == null) {
            return;
        }
        if (dedupeKey != null && notificationRepository.existsByRecipientUserIdAndDedupeKey(recipientUserId, dedupeKey)) {
            return;
        }
        Notification n = new Notification();
        n.setRecipientUserId(recipientUserId);
        n.setNotificationType(notificationType);
        n.setTitle(truncate(title, 200));
        n.setMessage(truncate(message, 500));
        n.setEntityType(entityType);
        n.setEntityId(entityId);
        n.setDedupeKey(dedupeKey != null ? truncate(dedupeKey, 160) : null);
        try {
            notificationRepository.save(n);
        } catch (DataIntegrityViolationException ignored) {
            // Concurrent or retried duplicate event safely ignored
        }
    }

    @Transactional
    public void notifyHrAdmins(
            String notificationType,
            String title,
            String message,
            String entityType,
            Long entityId,
            String dedupeKey
    ) {
        List<User> admins = userRepository.findAllByRoleOrderByNameAsc(Role.HR_ADMIN);
        for (User admin : admins) {
            notifyUser(admin.getId(), notificationType, title, message, entityType, entityId, dedupeKey);
        }
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) return "";
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
