package com.ulo.notifications;

import java.time.Instant;

public record NotificationResponse(
        Long id,
        String notificationType,
        String title,
        String message,
        String entityType,
        Long entityId,
        boolean read,
        Instant createdAt,
        Instant readAt
) {
    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(
                n.getId(),
                n.getNotificationType(),
                n.getTitle(),
                n.getMessage(),
                n.getEntityType(),
                n.getEntityId(),
                n.isRead(),
                n.getCreatedAt(),
                n.getReadAt()
        );
    }
}
