package com.ulo.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Password Recovery", description = "Secure email OTP password recovery endpoints")
public class PasswordResetController {

    private final PasswordResetService passwordResetService;

    public PasswordResetController(PasswordResetService passwordResetService) {
        this.passwordResetService = passwordResetService;
    }

    public record ForgotPasswordRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            String email
    ) {}

    public record VerifyResetOtpRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            String email,
            @NotBlank(message = "Recovery code is required")
            @Pattern(regexp = "\\d{6}", message = "Recovery code must be 6 digits")
            String otp
    ) {}

    public record ResetPasswordRequest(
            @NotBlank(message = "Reset session token is required")
            String resetToken,
            @NotBlank(message = "New password is required")
            @Size(min = 8, max = 128, message = "Password must be between 8 and 128 characters")
            String newPassword,
            @NotBlank(message = "Password confirmation is required")
            String confirmPassword
    ) {}

    @PostMapping("/forgot-password")
    @Operation(summary = "Request a password recovery OTP email")
    public Map<String, String> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request,
            HttpServletRequest httpRequest
    ) {
        String message = passwordResetService.requestRecovery(request.email(), extractClientIp(httpRequest));
        return Map.of("message", message);
    }

    @PostMapping("/resend-reset-otp")
    @Operation(summary = "Resend a password recovery OTP after cooldown")
    public Map<String, String> resendOtp(
            @Valid @RequestBody ForgotPasswordRequest request,
            HttpServletRequest httpRequest
    ) {
        String message = passwordResetService.resendOtp(request.email(), extractClientIp(httpRequest));
        return Map.of("message", message);
    }

    @PostMapping("/verify-reset-otp")
    @Operation(summary = "Verify 6-digit OTP and issue a single-use password reset token")
    public Map<String, String> verifyOtp(
            @Valid @RequestBody VerifyResetOtpRequest request,
            HttpServletRequest httpRequest
    ) {
        String resetToken = passwordResetService.verifyOtp(
                request.email(),
                request.otp(),
                extractClientIp(httpRequest)
        );
        return Map.of("resetToken", resetToken);
    }

    @PostMapping("/reset-password")
    @Operation(summary = "Complete password reset using the verified single-use reset token")
    public Map<String, String> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request,
            HttpServletRequest httpRequest
    ) {
        passwordResetService.resetPassword(
                request.resetToken(),
                request.newPassword(),
                request.confirmPassword(),
                extractClientIp(httpRequest)
        );
        return Map.of("message", "Your password has been reset successfully. Please sign in using your new password.");
    }

    private String extractClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
