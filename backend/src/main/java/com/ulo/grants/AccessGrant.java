package com.ulo.grants;

import com.ulo.employees.Employee;
import com.ulo.policies.PolicyApp;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Entity
@Table(name = "access_grants")
public class AccessGrant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_system", nullable = false, length = 50)
    private PolicyApp targetSystem;

    @Column(name = "entitlement_key", nullable = false, length = 150)
    private String entitlementKey;

    @Column(name = "external_account_id", length = 255)
    private String externalAccountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AccessGrantStatus status = AccessGrantStatus.ACTIVE;

    @Column(name = "granted_at", nullable = false)
    private Instant grantedAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "revocation_status", nullable = false, length = 32)
    private RevocationOperationStatus revocationStatus = RevocationOperationStatus.NONE;

    @Enumerated(EnumType.STRING)
    @Column(name = "revocation_initiator_type", length = 40)
    private RevocationInitiatorType revocationInitiatorType;

    @Column(name = "revocation_requested_by_user_id")
    private Long revocationRequestedByUserId;

    @Column(name = "revocation_reason", columnDefinition = "TEXT")
    private String revocationReason;

    @Column(name = "revocation_task_id")
    private Long revocationTaskId;

    @Column(name = "revocation_requested_at")
    private Instant revocationRequestedAt;

    @Column(name = "revocation_idempotency_key", length = 191)
    private String revocationIdempotencyKey;

    @Column(name = "revocation_attempt", nullable = false)
    private int revocationAttempt = 0;

    @Column(name = "execution_mode", length = 32)
    private String executionMode;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        this.createdAt = now;
        this.updatedAt = now;
        if (this.grantedAt == null) {
            this.grantedAt = now;
        }
        if (this.status == null) {
            this.status = AccessGrantStatus.ACTIVE;
        }
        if (this.revocationStatus == null) {
            this.revocationStatus = RevocationOperationStatus.NONE;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Employee getEmployee() { return employee; }
    public void setEmployee(Employee employee) { this.employee = employee; }

    public PolicyApp getTargetSystem() { return targetSystem; }
    public void setTargetSystem(PolicyApp targetSystem) { this.targetSystem = targetSystem; }

    public String getEntitlementKey() { return entitlementKey; }
    public void setEntitlementKey(String entitlementKey) { this.entitlementKey = entitlementKey; }

    public String getExternalAccountId() { return externalAccountId; }
    public void setExternalAccountId(String externalAccountId) { this.externalAccountId = externalAccountId; }

    public AccessGrantStatus getStatus() { return status; }
    public void setStatus(AccessGrantStatus status) { this.status = status; }

    public Instant getGrantedAt() { return grantedAt; }
    public void setGrantedAt(Instant grantedAt) { this.grantedAt = grantedAt; }

    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }

    public Instant getRevokedAt() { return revokedAt; }
    public void setRevokedAt(Instant revokedAt) { this.revokedAt = revokedAt; }

    public RevocationOperationStatus getRevocationStatus() { return revocationStatus; }
    public void setRevocationStatus(RevocationOperationStatus revocationStatus) { this.revocationStatus = revocationStatus; }

    public RevocationInitiatorType getRevocationInitiatorType() { return revocationInitiatorType; }
    public void setRevocationInitiatorType(RevocationInitiatorType revocationInitiatorType) { this.revocationInitiatorType = revocationInitiatorType; }

    public Long getRevocationRequestedByUserId() { return revocationRequestedByUserId; }
    public void setRevocationRequestedByUserId(Long revocationRequestedByUserId) { this.revocationRequestedByUserId = revocationRequestedByUserId; }

    public String getRevocationReason() { return revocationReason; }
    public void setRevocationReason(String revocationReason) { this.revocationReason = revocationReason; }

    public Long getRevocationTaskId() { return revocationTaskId; }
    public void setRevocationTaskId(Long revocationTaskId) { this.revocationTaskId = revocationTaskId; }

    public Instant getRevocationRequestedAt() { return revocationRequestedAt; }
    public void setRevocationRequestedAt(Instant revocationRequestedAt) { this.revocationRequestedAt = revocationRequestedAt; }

    public String getRevocationIdempotencyKey() { return revocationIdempotencyKey; }
    public void setRevocationIdempotencyKey(String revocationIdempotencyKey) { this.revocationIdempotencyKey = revocationIdempotencyKey; }

    public int getRevocationAttempt() { return revocationAttempt; }
    public void setRevocationAttempt(int revocationAttempt) { this.revocationAttempt = revocationAttempt; }

    public String getExecutionMode() { return executionMode; }
    public void setExecutionMode(String executionMode) { this.executionMode = executionMode; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
