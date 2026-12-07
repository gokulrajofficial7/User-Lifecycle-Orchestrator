package com.ulo.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.mail")
public class MailProperties {

    private String mode = "unconfigured";
    private String host = "";
    private int port = 587;
    private String username = "";
    private String password = "";
    private String from = "";
    private boolean smtpAuth = true;
    private boolean starttls = true;

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
    }

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getFrom() {
        return from;
    }

    public void setFrom(String from) {
        this.from = from;
    }

    public boolean isSmtpAuth() {
        return smtpAuth;
    }

    public void setSmtpAuth(boolean smtpAuth) {
        this.smtpAuth = smtpAuth;
    }

    public boolean isStarttls() {
        return starttls;
    }

    public void setStarttls(boolean starttls) {
        this.starttls = starttls;
    }

    public boolean isMailpitMode() {
        return "mailpit".equalsIgnoreCase(trimmed(mode));
    }

    public boolean isSmtpMode() {
        return "smtp".equalsIgnoreCase(trimmed(mode));
    }

    public boolean isExplicitlyUnconfigured() {
        String normalized = trimmed(mode);
        return normalized.isEmpty() || "unconfigured".equalsIgnoreCase(normalized);
    }

    public boolean isConfigured() {
        if (isExplicitlyUnconfigured()) {
            // Backward compatibility: if host & from are explicitly set while mode was omitted, treat as configured only if mode isn't 'unconfigured'.
            return false;
        }
        if (isMailpitMode()) {
            return !trimmed(host).isEmpty() && port > 0 && !trimmed(from).isEmpty();
        }
        if (isSmtpMode()) {
            return !trimmed(host).isEmpty()
                    && port > 0
                    && !trimmed(from).isEmpty()
                    && (!smtpAuth || (!trimmed(username).isEmpty() && !trimmed(password).isEmpty()));
        }
        return false;
    }

    public String configurationDiagnostic() {
        if (isExplicitlyUnconfigured()) {
            return "MAIL_MODE is unconfigured. Set MAIL_MODE=smtp (for Gmail SMTP) or MAIL_MODE=mailpit (for local Mailpit).";
        }
        if (isMailpitMode()) {
            if (trimmed(host).isEmpty() || port <= 0 || trimmed(from).isEmpty()) {
                return "Mailpit mode requires MAIL_HOST, MAIL_PORT, and MAIL_FROM.";
            }
            return "OK (mailpit)";
        }
        if (isSmtpMode()) {
            if (trimmed(host).isEmpty() || port <= 0 || trimmed(from).isEmpty()) {
                return "SMTP mode requires MAIL_HOST, MAIL_PORT, and MAIL_FROM.";
            }
            if (smtpAuth && (trimmed(username).isEmpty() || trimmed(password).isEmpty())) {
                return "SMTP mode with MAIL_SMTP_AUTH=true requires MAIL_USERNAME and MAIL_PASSWORD (Gmail App Password).";
            }
            return "OK (smtp)";
        }
        return "Unsupported MAIL_MODE '" + mode + "'. Supported values: smtp, mailpit, unconfigured.";
    }

    private static String trimmed(String value) {
        return value == null ? "" : value.trim();
    }
}
