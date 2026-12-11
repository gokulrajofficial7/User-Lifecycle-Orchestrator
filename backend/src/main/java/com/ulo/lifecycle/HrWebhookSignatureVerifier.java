package com.ulo.lifecycle;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;

/**
 * Constant-time HMAC-SHA256 signature and timestamp replay verifier for HR webhook payloads.
 */
public final class HrWebhookSignatureVerifier {

    private static final String HMAC_SHA256 = "HmacSHA256";

    private HrWebhookSignatureVerifier() {
    }

    public static VerificationResult verify(String secret,
                                            String timestampHeader,
                                            String signatureHeader,
                                            byte[] rawBody,
                                            long replayWindowSeconds,
                                            Instant now) {
        if (secret == null || secret.isBlank()) {
            return VerificationResult.failure("HR webhook secret is not configured");
        }
        if (timestampHeader == null || timestampHeader.isBlank() || signatureHeader == null || signatureHeader.isBlank()) {
            return VerificationResult.failure("Missing X-ULO-Timestamp or X-ULO-Signature header");
        }
        long epochSeconds;
        try {
            epochSeconds = Long.parseLong(timestampHeader.trim());
        } catch (NumberFormatException ex) {
            return VerificationResult.failure("Invalid X-ULO-Timestamp header");
        }
        long ageSeconds = Math.abs(now.getEpochSecond() - epochSeconds);
        if (ageSeconds > Math.max(replayWindowSeconds, 1L)) {
            return VerificationResult.failure("HR webhook timestamp outside replay window");
        }

        String normalizedSig = signatureHeader.trim();
        if (normalizedSig.startsWith("sha256=")) {
            normalizedSig = normalizedSig.substring("sha256=".length());
        }

        String expectedHex = computeSignatureHex(secret, timestampHeader.trim(), rawBody);
        boolean matches = MessageDigest.isEqual(
                expectedHex.getBytes(StandardCharsets.UTF_8),
                normalizedSig.toLowerCase().getBytes(StandardCharsets.UTF_8)
        );
        if (!matches) {
            return VerificationResult.failure("Invalid HR webhook HMAC signature");
        }
        return VerificationResult.ok();
    }

    public static String computeSignatureHex(String secret, String timestamp, byte[] rawBody) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            mac.update((timestamp + ".").getBytes(StandardCharsets.UTF_8));
            byte[] digest = mac.doFinal(rawBody != null ? rawBody : new byte[0]);
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256 signature", ex);
        }
    }

    public record VerificationResult(boolean valid, String reason) {
        public static VerificationResult ok() {
            return new VerificationResult(true, null);
        }

        public static VerificationResult failure(String reason) {
            return new VerificationResult(false, reason);
        }
    }
}
