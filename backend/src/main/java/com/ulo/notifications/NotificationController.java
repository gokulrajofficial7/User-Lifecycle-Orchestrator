package com.ulo.notifications;

import com.ulo.auth.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Notifications", description = "Recipient-isolated user notification endpoints")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    @Operation(summary = "List notifications for the currently authenticated user")
    public List<NotificationResponse> list(@AuthenticationPrincipal UserPrincipal principal) {
        return notificationService.listForUser(principal.id());
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Get unread notification count for the currently authenticated user")
    public Map<String, Long> unreadCount(@AuthenticationPrincipal UserPrincipal principal) {
        return Map.of("unreadCount", notificationService.unreadCount(principal.id()));
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "Mark one notification belonging to the current user as read")
    public NotificationResponse markAsRead(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return notificationService.markAsRead(id, principal.id());
    }

    @PatchMapping("/read-all")
    @Operation(summary = "Mark all notifications belonging to the current user as read")
    public Map<String, Integer> markAllAsRead(@AuthenticationPrincipal UserPrincipal principal) {
        return Map.of("updated", notificationService.markAllAsRead(principal.id()));
    }

    @PatchMapping("/read-batch")
    @Operation(summary = "Mark only the displayed notification IDs belonging to the current user as read")
    public NotificationService.BatchReadResult markBatchAsRead(
            @RequestBody(required = false) BatchReadRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        List<Long> ids = request != null ? request.ids() : List.of();
        return notificationService.markBatchAsRead(principal.id(), ids);
    }

    public record BatchReadRequest(List<Long> ids) {
    }
}
