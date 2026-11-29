package com.ulo.auth;

public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        UserSummaryDto user
) {
}
