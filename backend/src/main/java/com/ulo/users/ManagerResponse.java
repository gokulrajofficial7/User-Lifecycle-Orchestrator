package com.ulo.users;

import java.time.Instant;

public record ManagerResponse(
        Long id,
        String name,
        String email,
        Role role,
        boolean active,
        Instant createdAt
) {
    public static ManagerResponse from(User user) {
        return new ManagerResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.isActive(),
                user.getCreatedAt()
        );
    }
}
