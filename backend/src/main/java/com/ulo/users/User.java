package com.ulo.users;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Role role;

    @Column(nullable = false)
    private boolean active = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_security_status", nullable = false, length = 32)
    private AccountSecurityStatus accountSecurityStatus = AccountSecurityStatus.ACTIVE;

    @Column(name = "token_version", nullable = false)
    private long tokenVersion = 0L;

    @Column(name = "suspended_at")
    private Instant suspendedAt;

    @Column(name = "suspended_by_user_id")
    private Long suspendedByUserId;

    @Column(name = "suspension_reason", columnDefinition = "TEXT")
    private String suspensionReason;

    @Column(name = "reactivated_at")
    private Instant reactivatedAt;

    @Column(name = "reactivated_by_user_id")
    private Long reactivatedByUserId;

    @Column(name = "reactivation_reason", columnDefinition = "TEXT")
    private String reactivationReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public AccountSecurityStatus getAccountSecurityStatus() {
        return accountSecurityStatus;
    }

    public void setAccountSecurityStatus(AccountSecurityStatus accountSecurityStatus) {
        this.accountSecurityStatus = accountSecurityStatus;
    }

    public long getTokenVersion() {
        return tokenVersion;
    }

    public void setTokenVersion(long tokenVersion) {
        this.tokenVersion = tokenVersion;
    }

    public Instant getSuspendedAt() {
        return suspendedAt;
    }

    public void setSuspendedAt(Instant suspendedAt) {
        this.suspendedAt = suspendedAt;
    }

    public Long getSuspendedByUserId() {
        return suspendedByUserId;
    }

    public void setSuspendedByUserId(Long suspendedByUserId) {
        this.suspendedByUserId = suspendedByUserId;
    }

    public String getSuspensionReason() {
        return suspensionReason;
    }

    public void setSuspensionReason(String suspensionReason) {
        this.suspensionReason = suspensionReason;
    }

    public Instant getReactivatedAt() {
        return reactivatedAt;
    }

    public void setReactivatedAt(Instant reactivatedAt) {
        this.reactivatedAt = reactivatedAt;
    }

    public Long getReactivatedByUserId() {
        return reactivatedByUserId;
    }

    public void setReactivatedByUserId(Long reactivatedByUserId) {
        this.reactivatedByUserId = reactivatedByUserId;
    }

    public String getReactivationReason() {
        return reactivationReason;
    }

    public void setReactivationReason(String reactivationReason) {
        this.reactivationReason = reactivationReason;
    }
}
