package com.ulo.auth;

import com.ulo.users.Role;
import com.ulo.users.User;

public record UserSummaryDto(
        Long id,
        String name,
        String email,
        Role role
) {
    public static UserSummaryDto from(User user) {
        return new UserSummaryDto(user.getId(), user.getName(), user.getEmail(), user.getRole());
    }

    public static UserSummaryDto from(UserPrincipal principal) {
        return new UserSummaryDto(principal.id(), principal.name(), principal.email(), principal.role());
    }
}
