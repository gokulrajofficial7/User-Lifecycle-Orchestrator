package com.ulo.auth;

import com.ulo.audit.AuditService;
import com.ulo.common.exception.BadRequestException;
import com.ulo.common.exception.ServiceUnavailableException;
import com.ulo.common.security.ApiRateLimiter;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;

@Service
public class PasswordResetService {

    static final int OTP_EXPIRY_MINUTES = 10;
    static final int RESET_TOKEN_EXPIRY_MINUTES = 10;
    static final int RESEND_COOLDOWN_SECONDS = 60;
    static final int MAX_ATTEMPTS = 5;

    static final String GENERIC_RECOVERY_MESSAGE =
            "If an account exists for this email address, a recovery code will be sent shortly.";

    private final UserRepository userRepository;
    private final PasswordResetOtpRepository otpRepository;
    private final RecoveryEmailService recoveryEmailService;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final ApiRateLimiter apiRateLimiter;
    private final TokenRevocationService tokenRevocationService;
    private final SecureRandom secureRandom = new SecureRandom();

    public PasswordResetService(
            UserRepository userRepository,
            PasswordResetOtpRepository otpRepository,
            RecoveryEmailService recoveryEmailService,
            PasswordEncoder passwordEncoder,
            AuditService auditService,
            ApiRateLimiter apiRateLimiter,
            TokenRevocationService tokenRevocationService
    ) {
        this.userRepository = userRepository;
        this.otpRepository = otpRepository;
        this.recoveryEmailService = recoveryEmailService;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.apiRateLimiter = apiRateLimiter;
        this.tokenRevocationService = tokenRevocationService;
    }

    @Transactional(noRollbackFor = ServiceUnavailableException.class)
    public String requestRecovery(String rawEmail, String clientIp) {
        String email = normalizeEmail(rawEmail);
        apiRateLimiter.checkAndConsume("pwd-reset-ip:" + clientIp, 10, 300);
        apiRateLimiter.checkAndConsume("pwd-reset-email:" + email, 5, 300);
        recoveryEmailService.ensureConfigured();

        Optional<User> userOpt = userRepository.findByEmailIgnoreCase(email);
        if (userOpt.isEmpty()) {
            return GENERIC_RECOVERY_MESSAGE;
        }

        User user = userOpt.get();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        otpRepository.invalidateOutstandingForUser(user.getId(), now);

        issueAndSendOtp(user, now, "PASSWORD_RESET_REQUESTED", clientIp);
        return GENERIC_RECOVERY_MESSAGE;
    }

    @Transactional(noRollbackFor = {BadRequestException.class, ServiceUnavailableException.class})
    public String resendOtp(String rawEmail, String clientIp) {
        String email = normalizeEmail(rawEmail);
        apiRateLimiter.checkAndConsume("pwd-reset-resend-ip:" + clientIp, 10, 300);
        apiRateLimiter.checkAndConsume("pwd-reset-resend-email:" + email, 5, 300);
        recoveryEmailService.ensureConfigured();

        Optional<User> userOpt = userRepository.findByEmailIgnoreCase(email);
        if (userOpt.isEmpty()) {
            return GENERIC_RECOVERY_MESSAGE;
        }

        User user = userOpt.get();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        Optional<PasswordResetOtp> existing = otpRepository.findLatestActiveForUserForUpdate(user.getId());
        if (existing.isPresent() && existing.get().getResendAfter().isAfter(now)) {
            throw new BadRequestException("Please wait before requesting another recovery code.");
        }

        otpRepository.invalidateOutstandingForUser(user.getId(), now);
        issueAndSendOtp(user, now, "PASSWORD_RESET_RESENT", clientIp);
        return GENERIC_RECOVERY_MESSAGE;
    }

    @Transactional(noRollbackFor = BadRequestException.class)
    public String verifyOtp(String rawEmail, String rawOtp, String clientIp) {
        String email = normalizeEmail(rawEmail);
        String otp = rawOtp == null ? "" : rawOtp.trim();
        apiRateLimiter.checkAndConsume("pwd-verify-ip:" + clientIp, 15, 300);
        apiRateLimiter.checkAndConsume("pwd-verify-email:" + email, 10, 300);

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new BadRequestException("Invalid or expired recovery code."));

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        PasswordResetOtp record = otpRepository.findLatestActiveForUserForUpdate(user.getId())
                .orElseThrow(() -> new BadRequestException("Invalid or expired recovery code."));

        if (record.getExpiresAt().isBefore(now) || record.getVerifiedAt() != null) {
            record.setInvalidatedAt(now);
            otpRepository.save(record);
            auditService.recordInNewTransaction(
                    user.getEmail(),
                    "PASSWORD_RESET_OTP_EXPIRED",
                    "USER",
                    String.valueOf(user.getId()),
                    Map.of("clientIp", clientIp)
            );
            throw new BadRequestException("Invalid or expired recovery code.");
        }

        if (record.getAttempts() >= record.getMaxAttempts()) {
            record.setInvalidatedAt(now);
            otpRepository.save(record);
            throw new BadRequestException("Maximum verification attempts exceeded. Request a new code.");
        }

        String candidateHash = sha256Hex(otp + ":" + user.getId());
        boolean matches = constantTimeEquals(record.getOtpHash(), candidateHash);
        if (!matches) {
            int nextAttempts = record.getAttempts() + 1;
            record.setAttempts(nextAttempts);
            if (nextAttempts >= record.getMaxAttempts()) {
                record.setInvalidatedAt(now);
            }
            otpRepository.save(record);
            auditService.recordInNewTransaction(
                    user.getEmail(),
                    "PASSWORD_RESET_OTP_FAILED",
                    "USER",
                    String.valueOf(user.getId()),
                    Map.of("attempts", nextAttempts, "clientIp", clientIp)
            );
            throw new BadRequestException("Invalid or expired recovery code.");
        }

        String resetToken = generateResetToken();
        record.setVerifiedAt(now);
        record.setResetTokenHash(sha256Hex(resetToken));
        record.setResetTokenExpiresAt(now.plus(RESET_TOKEN_EXPIRY_MINUTES, ChronoUnit.MINUTES));
        otpRepository.save(record);

        auditService.record(
                user.getEmail(),
                "PASSWORD_RESET_OTP_VERIFIED",
                "USER",
                String.valueOf(user.getId()),
                Map.of("clientIp", clientIp)
        );
        return resetToken;
    }

    @Transactional
    public void resetPassword(String rawResetToken, String newPassword, String confirmPassword, String clientIp) {
        apiRateLimiter.checkAndConsume("pwd-complete-ip:" + clientIp, 10, 300);

        if (newPassword == null || newPassword.isBlank() || newPassword.length() < 8) {
            throw new BadRequestException("New password must be at least 8 characters.");
        }
        if (!newPassword.equals(confirmPassword)) {
            throw new BadRequestException("Password confirmation does not match.");
        }
        if (rawResetToken == null || rawResetToken.isBlank()) {
            throw new BadRequestException("Invalid or expired password reset session.");
        }

        String tokenHash = sha256Hex(rawResetToken.trim());
        PasswordResetOtp record = otpRepository.findByResetTokenHashForUpdate(tokenHash)
                .orElseThrow(() -> new BadRequestException("Invalid or expired password reset session."));

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (record.getVerifiedAt() == null
                || record.getConsumedAt() != null
                || record.getInvalidatedAt() != null
                || record.getResetTokenExpiresAt() == null
                || record.getResetTokenExpiresAt().isBefore(now)) {
            throw new BadRequestException("Invalid or expired password reset session.");
        }

        User user = userRepository.findById(record.getUserId())
                .orElseThrow(() -> new BadRequestException("Invalid or expired password reset session."));

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        record.setConsumedAt(now);
        otpRepository.save(record);
        otpRepository.invalidateOutstandingForUser(user.getId(), now);
        tokenRevocationService.revokeAllForUser(user.getId());

        auditService.record(
                user.getEmail(),
                "PASSWORD_RESET_COMPLETED",
                "USER",
                String.valueOf(user.getId()),
                Map.of("clientIp", clientIp)
        );
    }

    private void issueAndSendOtp(User user, Instant now, String auditAction, String clientIp) {
        String otp = String.format("%06d", secureRandom.nextInt(1_000_000));

        PasswordResetOtp entity = new PasswordResetOtp();
        entity.setUserId(user.getId());
        entity.setOtpHash(sha256Hex(otp + ":" + user.getId()));
        entity.setExpiresAt(now.plus(OTP_EXPIRY_MINUTES, ChronoUnit.MINUTES));
        entity.setResendAfter(now.plusSeconds(RESEND_COOLDOWN_SECONDS));
        entity.setMaxAttempts(MAX_ATTEMPTS);
        otpRepository.save(entity);

        try {
            recoveryEmailService.sendRecoveryOtp(user.getEmail(), otp, OTP_EXPIRY_MINUTES);
        } catch (ServiceUnavailableException ex) {
            entity.setInvalidatedAt(now);
            otpRepository.save(entity);
            auditService.record(
                    user.getEmail(),
                    auditAction + "_FAILED",
                    "USER",
                    String.valueOf(user.getId()),
                    Map.of("emailDelivered", false, "clientIp", clientIp)
            );
            throw ex;
        }

        auditService.record(
                user.getEmail(),
                auditAction,
                "USER",
                String.valueOf(user.getId()),
                Map.of("emailDelivered", true, "clientIp", clientIp)
        );
    }

    private String generateResetToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String normalizeEmail(String email) {
        if (email == null) return "";
        return email.trim().toLowerCase();
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8)
        );
    }
}
