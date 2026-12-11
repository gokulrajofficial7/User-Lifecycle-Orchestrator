package com.ulo.auth;

import com.ulo.common.config.JwtProperties;
import com.ulo.users.Role;
import com.ulo.users.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    private static final int MIN_SECRET_BYTES = 32;

    private final JwtProperties jwtProperties;
    private final Environment environment;
    private SecretKey signingKey;

    public JwtService(JwtProperties jwtProperties, Environment environment) {
        this.jwtProperties = jwtProperties;
        this.environment = environment;
    }

    @PostConstruct
    void init() {
        String secret = jwtProperties.getSecret();
        boolean isProd = environment.acceptsProfiles(Profiles.of("prod"));

        if (secret == null || secret.isBlank()) {
            if (isProd) {
                throw new IllegalStateException("JWT_SECRET must be configured in production");
            }
            throw new IllegalStateException("app.jwt.secret must not be blank");
        }

        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < MIN_SECRET_BYTES) {
            if (isProd) {
                throw new IllegalStateException("JWT_SECRET must be at least 32 bytes in production");
            }
            throw new IllegalStateException("app.jwt.secret must be at least 32 bytes");
        }

        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    public String generateToken(User user) {
        Instant now = Instant.now();
        Instant expiry = now.plusMillis(jwtProperties.getExpirationMs());

        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(user.getEmail())
                .issuer(jwtProperties.getIssuer())
                .audience().add(jwtProperties.getAudience()).and()
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .claim("uid", user.getId())
                .claim("name", user.getName())
                .claim("role", user.getRole().name())
                .claim("tv", user.getTokenVersion())
                .signWith(signingKey)
                .compact();
    }

    public Claims parseAndValidate(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .requireIssuer(jwtProperties.getIssuer())
                .requireAudience(jwtProperties.getAudience())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public UserPrincipal toPrincipal(Claims claims) {
        Long id = claims.get("uid", Number.class).longValue();
        String name = claims.get("name", String.class);
        String email = claims.getSubject();
        Role role = Role.valueOf(claims.get("role", String.class));
        return new UserPrincipal(id, name, email, role);
    }

    public long getExpirationSeconds() {
        return jwtProperties.getExpirationMs() / 1000L;
    }
}
