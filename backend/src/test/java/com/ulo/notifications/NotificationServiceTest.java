package com.ulo.notifications;

import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("local")
class NotificationServiceTest {

    @Autowired
    private NotificationService notificationService;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User userA;
    private User userB;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
        userA = saveUser("notif.a." + System.nanoTime() + "@technova.dev", Role.HR_ADMIN);
        userB = saveUser("notif.b." + System.nanoTime() + "@technova.dev", Role.MANAGER);
    }

    @Test
    void marksOnlyDisplayedIdsReadLeavesNewlyArrivedUnreadAndProtectsCrossUserIds() {
        notificationService.notifyUser(userA.getId(), "APPROVAL_PENDING", "A", "Msg A", "APPROVAL", 1L, "k1-" + System.nanoTime());
        notificationService.notifyUser(userA.getId(), "APPROVAL_PENDING", "B", "Msg B", "APPROVAL", 2L, "k2-" + System.nanoTime());
        notificationService.notifyUser(userA.getId(), "APPROVAL_PENDING", "C", "Msg C", "APPROVAL", 3L, "k3-" + System.nanoTime());
        notificationService.notifyUser(userB.getId(), "APPROVAL_PENDING", "Other", "Msg B-user", "APPROVAL", 4L, "k4-" + System.nanoTime());

        List<Long> displayedIdsForA = notificationService.listForUser(userA.getId())
                .stream()
                .map(NotificationResponse::id)
                .toList();
        Long otherUserNotifId = notificationService.listForUser(userB.getId()).get(0).id();

        // New notification D arrives for user A after list was fetched
        notificationService.notifyUser(userA.getId(), "APPROVAL_PENDING", "D", "Msg D", "APPROVAL", 5L, "k5-" + System.nanoTime());

        List<Long> batchWithCrossUser = new java.util.ArrayList<>(displayedIdsForA);
        batchWithCrossUser.add(otherUserNotifId);

        NotificationService.BatchReadResult res = notificationService.markBatchAsRead(userA.getId(), batchWithCrossUser);
        assertThat(res.updated()).isEqualTo(3);
        assertThat(res.unreadCount()).isEqualTo(1L); // D remains unread
        assertThat(notificationService.unreadCount(userB.getId())).isEqualTo(1L); // Other user's notification untouched

        // Idempotent repeat call
        NotificationService.BatchReadResult repeat = notificationService.markBatchAsRead(userA.getId(), displayedIdsForA);
        assertThat(repeat.updated()).isZero();
        assertThat(repeat.unreadCount()).isEqualTo(1L);
    }

    private User saveUser(String email, Role role) {
        User u = new User();
        u.setEmail(email);
        u.setName("Notif Tester");
        u.setRole(role);
        u.setPasswordHash(passwordEncoder.encode("Pass@12345"));
        u.setActive(true);
        return userRepository.save(u);
    }
}
