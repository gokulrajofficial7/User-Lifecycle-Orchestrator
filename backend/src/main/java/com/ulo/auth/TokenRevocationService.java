package com.ulo.auth;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bounded, concurrency-safe in-memory JWT revocation store keyed by token ID (jti).
 * Note: single-instance only; revocations reset on process restart.
 */
@Component
public class TokenRevocationService {

    private static final int MAX_ENTRIES = 10_000;
    private final ConcurrentHashMap<String, Instant> revokedTokens = new ConcurrentHashMap<>();

    public void revoke(String jti, Instant expiresAt) {
        if (jti == null || jti.isBlank()) {
            return;
        }
        Instant now = Instant.now();
        if (revokedTokens.size() >= MAX_ENTRIES) {
            revokedTokens.entrySet().removeIf(entry -> entry.getValue().isBefore(now));
        }
        Instant effectiveExpiry = expiresAt != null ? expiresAt : now.plusSeconds(3600);
        revokedTokens.put(jti, effectiveExpiry);
    }

    public boolean isRevoked(String jti) {
        if (jti == null || jti.isBlank()) {
            return false;
        }
        Instant exp = revokedTokens.get(jti);
        if (exp == null) {
            return false;
        }
        if (exp.isBefore(Instant.now())) {
            revokedTokens.remove(jti, exp);
            return false;
        }
        return true;
    }
}
