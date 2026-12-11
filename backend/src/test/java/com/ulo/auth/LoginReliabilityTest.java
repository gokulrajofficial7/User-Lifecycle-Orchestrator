package com.ulo.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ulo.common.config.JwtProperties;
import com.ulo.common.exception.GlobalExceptionHandler;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class LoginReliabilityTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtProperties jwtProperties;
    @Autowired private ObjectMapper objectMapper;

    private String email;
    private String rawPassword;
    private User user;

    @BeforeEach
    void setUp() {
        String suffix = String.valueOf(System.nanoTime());
        email = "rel-" + suffix + "@test.local";
        rawPassword = "ValidPassword#123";
        User u = new User();
        u.setName("Reliability User");
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode(rawPassword));
        u.setRole(Role.HR_ADMIN);
        u.setActive(true);
        user = userRepository.save(u);
    }

    private String buildExpiredToken() {
        SecretKey key = Keys.hmacShaKeyFor(jwtProperties.getSecret().getBytes(StandardCharsets.UTF_8));
        Instant past = Instant.now().minusSeconds(7200);
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(user.getEmail())
                .issuer(jwtProperties.getIssuer())
                .audience().add(jwtProperties.getAudience()).and()
                .issuedAt(Date.from(past.minusSeconds(3600)))
                .expiration(Date.from(past))
                .claim("uid", user.getId())
                .claim("name", user.getName())
                .claim("role", user.getRole().name())
                .signWith(key)
                .compact();
    }

    @Test
    void repeatedLoginMeLogoutCycleWorksAndToleratesExpiredOrMalformedTokens() throws Exception {
        String loginBody = "{\"email\":\"" + email + "\",\"password\":\"" + rawPassword + "\"}";
        String expiredToken = buildExpiredToken();

        // Expired and malformed tokens on protected /me return 401 cleanly
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer bad.jwt.token"))
                .andExpect(status().isUnauthorized());

        // Login succeeds even when stale expired or malformed Authorization header is attached
        mockMvc.perform(post("/api/v1/auth/login")
                        .header("Authorization", "Bearer " + expiredToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value(email));

        // 5x repeated login -> /me -> logout cycle
        for (int i = 0; i < 5; i++) {
            MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginBody))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode json = objectMapper.readTree(loginRes.getResponse().getContentAsString());
            String token = json.get("accessToken").asText();

            mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.email").value(email));

            mockMvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + token))
                    .andExpect(status().isNoContent());

            // Revoked token is rejected on /me
            mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void invalidPasswordAndUnknownUserReturn401() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"WrongPassword!\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid credentials"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"missing-" + System.nanoTime() + "@test.local\",\"password\":\"WrongPassword!\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid credentials"));
    }

    @Test
    void databaseConnectivityFailureReturns503WithoutLeakingSecrets() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        var response = handler.handleDatabaseUnavailable(
                new CannotGetJdbcConnectionException("jdbc:mysql://secret-host/ulo_db password=secret")
        );
        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getDetail()).doesNotContain("jdbc:mysql", "secret");
    }
}
