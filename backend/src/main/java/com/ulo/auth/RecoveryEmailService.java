package com.ulo.auth;

import com.ulo.common.exception.ServiceUnavailableException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Properties;

/**
 * Real SMTP email sender for password recovery OTP and lifecycle notifications.
 * Supports explicit modes (`smtp` for Gmail SMTP, `mailpit` for local Mailpit, or `unconfigured`).
 * Never logs raw OTPs, passwords, or SMTP credentials.
 */
@Service
public class RecoveryEmailService {

    private static final Logger log = LoggerFactory.getLogger(RecoveryEmailService.class);

    private final MailProperties mailProperties;
    private final ObjectProvider<JavaMailSender> springMailSenderProvider;

    public RecoveryEmailService(
            MailProperties mailProperties,
            ObjectProvider<JavaMailSender> springMailSenderProvider
    ) {
        this.mailProperties = mailProperties;
        this.springMailSenderProvider = springMailSenderProvider;
    }

    public boolean isConfigured() {
        return mailProperties.isConfigured() || springMailSenderProvider.getIfAvailable() != null;
    }

    public void ensureConfigured() {
        if (!isConfigured()) {
            log.warn("Email delivery requested while mail is unconfigured: {}", mailProperties.configurationDiagnostic());
            throw new ServiceUnavailableException(
                    "Email delivery is not configured on this server. Set MAIL_MODE=smtp (Gmail) or MAIL_MODE=mailpit."
            );
        }
    }

    public void sendRecoveryOtp(String recipientEmail, String otp, int expiryMinutes) {
        ensureConfigured();
        JavaMailSender sender = resolveSender();
        if (sender == null) {
            throw new ServiceUnavailableException("Email delivery is not configured on this server.");
        }

        String fromAddress = resolveFromAddress();
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(fromAddress);
            helper.setTo(recipientEmail);
            helper.setSubject("Orchestrator — Password Recovery Code");

            String textBody = """
                    Orchestrator — User Lifecycle Console

                    We received a request to reset the password for your Orchestrator account.

                    Your 6-digit password recovery code is: %s

                    This code expires in %d minutes and can only be used once.

                    Security Notice: If you did not request a password reset, you can safely ignore this email. Your password has not been changed.
                    """.formatted(otp, expiryMinutes);

            String htmlBody = """
                    <div style="font-family: 'IBM Plex Sans', Arial, sans-serif; color: #1B1F23; max-width: 520px; margin: 0 auto; padding: 24px; border: 1px solid #D0D5DD; border-radius: 8px; background: #FFFFFF;">
                      <h2 style="margin: 0 0 8px 0; color: #134E4A; font-size: 20px;">Orchestrator</h2>
                      <p style="margin: 0 0 16px 0; color: #4A5259; font-size: 14px;">User Lifecycle Console</p>
                      <p style="margin: 0 0 16px 0; font-size: 15px; line-height: 1.5;">
                        We received a request to reset your Orchestrator account password. Enter the verification code below to continue:
                      </p>
                      <div style="margin: 20px 0; padding: 16px; text-align: center; background: #F6F7F8; border: 1px solid #D0D5DD; border-radius: 8px;">
                        <span style="font-family: 'IBM Plex Mono', monospace; font-size: 28px; font-weight: 700; letter-spacing: 6px; color: #0F766E;">%s</span>
                      </div>
                      <p style="margin: 0 0 16px 0; font-size: 14px; color: #4A5259;">
                        This code expires in <strong>%d minutes</strong> and can be used once.
                      </p>
                      <p style="margin: 0; padding-top: 12px; border-top: 1px solid #D0D5DD; font-size: 13px; color: #6B737A;">
                        Security warning: If you did not request this code, ignore this message. Never share this code with anyone.
                      </p>
                    </div>
                    """.formatted(otp, expiryMinutes);

            helper.setText(textBody, htmlBody);
            sender.send(message);
        } catch (ServiceUnavailableException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Failed to deliver password recovery OTP email via {} mode: {}", mailProperties.getMode(), ex.getClass().getSimpleName());
            throw new ServiceUnavailableException(
                    "Unable to deliver recovery email right now. Please verify SMTP settings or try again later."
            );
        }
    }

    /**
     * Best-effort SMTP email delivery for HR_ADMIN, MANAGER, and EMPLOYEE lifecycle notifications.
     * Returns true if SMTP accepted the message, false if unconfigured or delivery failed.
     */
    public boolean sendLifecycleEmail(String recipientEmail, String subject, String heading, String bodyText) {
        if (recipientEmail == null || recipientEmail.isBlank() || !isConfigured()) {
            return false;
        }
        JavaMailSender sender = resolveSender();
        if (sender == null) {
            return false;
        }

        String fromAddress = resolveFromAddress();
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(fromAddress);
            helper.setTo(recipientEmail.trim());
            helper.setSubject(subject);

            String textBody = """
                    Orchestrator — User Lifecycle Console (TechNova)

                    %s

                    %s
                    """.formatted(heading, bodyText);

            String htmlBody = """
                    <div style="font-family: 'IBM Plex Sans', Arial, sans-serif; color: #1B1F23; max-width: 560px; margin: 0 auto; padding: 24px; border: 1px solid #D0D5DD; border-radius: 8px; background: #FFFFFF;">
                      <h2 style="margin: 0 0 6px 0; color: #134E4A; font-size: 20px;">Orchestrator</h2>
                      <p style="margin: 0 0 18px 0; color: #4A5259; font-size: 13px;">TechNova Workspace · Identity Lifecycle Notification</p>
                      <h3 style="margin: 0 0 10px 0; color: #1B1F23; font-size: 16px;">%s</h3>
                      <p style="margin: 0 0 16px 0; font-size: 14px; line-height: 1.55; color: #2D3339;">%s</p>
                      <p style="margin: 0; padding-top: 12px; border-top: 1px solid #D0D5DD; font-size: 12px; color: #6B737A;">
                        This is an automated lifecycle notification from Orchestrator.
                      </p>
                    </div>
                    """.formatted(escapeHtml(heading), escapeHtml(bodyText));

            helper.setText(textBody, htmlBody);
            sender.send(message);
            return true;
        } catch (Exception ex) {
            log.warn("Lifecycle email delivery failed via {} mode: {}", mailProperties.getMode(), ex.getClass().getSimpleName());
            return false;
        }
    }

    private String resolveFromAddress() {
        return (mailProperties.getFrom() != null && !mailProperties.getFrom().isBlank())
                ? mailProperties.getFrom().trim()
                : "orchestrator@technova.local";
    }

    private JavaMailSender resolveSender() {
        if (mailProperties.isConfigured()) {
            JavaMailSenderImpl impl = new JavaMailSenderImpl();
            impl.setHost(mailProperties.getHost().trim());
            impl.setPort(mailProperties.getPort());
            if (mailProperties.isSmtpMode()) {
                if (mailProperties.getUsername() != null && !mailProperties.getUsername().isBlank()) {
                    impl.setUsername(mailProperties.getUsername().trim());
                }
                if (mailProperties.getPassword() != null && !mailProperties.getPassword().isBlank()) {
                    impl.setPassword(mailProperties.getPassword());
                }
            }
            Properties props = impl.getJavaMailProperties();
            props.put("mail.transport.protocol", "smtp");
            boolean auth = mailProperties.isSmtpMode() && mailProperties.isSmtpAuth();
            boolean tls = mailProperties.isSmtpMode() && mailProperties.isStarttls();
            props.put("mail.smtp.auth", String.valueOf(auth));
            props.put("mail.smtp.starttls.enable", String.valueOf(tls));
            props.put("mail.smtp.connectiontimeout", "5000");
            props.put("mail.smtp.timeout", "5000");
            props.put("mail.smtp.writetimeout", "5000");
            return impl;
        }
        return springMailSenderProvider.getIfAvailable();
    }

    private static String escapeHtml(String input) {
        if (input == null) return "";
        return input
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
