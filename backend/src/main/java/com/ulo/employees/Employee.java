package com.ulo.employees;

import com.ulo.users.AccountSecurityStatus;
import com.ulo.users.User;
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
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Entity
@Table(name = "employees")
public class Employee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "employee_code", nullable = false, unique = true, length = 64)
    private String employeeCode;

    @Column(name = "full_name", nullable = false, length = 150)
    private String name;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "github_username", length = 100)
    private String githubUsername;

    @Column(name = "discord_id", length = 100)
    private String discordId;

    @Column(nullable = false, length = 100)
    private String department;

    @Column(name = "job_title", nullable = false, length = 100)
    private String jobRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "employment_type", nullable = false, length = 50)
    private EmploymentType employmentType;

    @Column(length = 150)
    private String location;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "manager_id")
    private User manager;

    @Column(name = "user_id", unique = true)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private EmployeeStatus status = EmployeeStatus.DRAFT;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "expiry_date")
    private LocalDate expiryDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "plan_version", nullable = false)
    private Long planVersion = 0L;

    @Column(name = "revocation_due_at")
    private Instant revocationDueAt;

    @Column(name = "revocation_completed_at")
    private Instant revocationCompletedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_security_status", nullable = false, length = 32)
    private AccountSecurityStatus accountSecurityStatus = AccountSecurityStatus.ACTIVE;

    @Column(name = "suspended_at")
    private Instant suspendedAt;

    @Column(name = "suspended_by_name", length = 150)
    private String suspendedByName;

    @Column(name = "suspension_reason", columnDefinition = "TEXT")
    private String suspensionReason;

    @Column(name = "reactivated_at")
    private Instant reactivatedAt;

    @Column(name = "reactivated_by_name", length = 150)
    private String reactivatedByName;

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
        if (this.employeeCode == null || this.employeeCode.isBlank()) {
            this.employeeCode = "EMP-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        }
        if (this.status == null) {
            this.status = EmployeeStatus.DRAFT;
        }
        if (this.planVersion == null) {
            this.planVersion = 0L;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getEmployeeCode() { return employeeCode; }
    public void setEmployeeCode(String employeeCode) { this.employeeCode = employeeCode; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getGithubUsername() { return githubUsername; }
    public void setGithubUsername(String githubUsername) { this.githubUsername = githubUsername; }

    public String getDiscordId() { return discordId; }
    public void setDiscordId(String discordId) { this.discordId = discordId; }

    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }

    public String getJobRole() { return jobRole; }
    public void setJobRole(String jobRole) { this.jobRole = jobRole; }

    public EmploymentType getEmploymentType() { return employmentType; }
    public void setEmploymentType(EmploymentType employmentType) { this.employmentType = employmentType; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public User getManager() { return manager; }
    public void setManager(User manager) { this.manager = manager; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public EmployeeStatus getStatus() { return status; }
    public void setStatus(EmployeeStatus status) { this.status = status; }

    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }

    public LocalDate getExpiryDate() { return expiryDate; }
    public void setExpiryDate(LocalDate expiryDate) { this.expiryDate = expiryDate; }

    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }

    public Long getPlanVersion() { return planVersion; }
    public void setPlanVersion(Long planVersion) { this.planVersion = planVersion; }

    public Instant getRevocationDueAt() { return revocationDueAt; }
    public void setRevocationDueAt(Instant revocationDueAt) { this.revocationDueAt = revocationDueAt; }

    public Instant getRevocationCompletedAt() { return revocationCompletedAt; }
    public void setRevocationCompletedAt(Instant revocationCompletedAt) { this.revocationCompletedAt = revocationCompletedAt; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    public AccountSecurityStatus getAccountSecurityStatus() { return accountSecurityStatus; }
    public void setAccountSecurityStatus(AccountSecurityStatus accountSecurityStatus) { this.accountSecurityStatus = accountSecurityStatus; }

    public Instant getSuspendedAt() { return suspendedAt; }
    public void setSuspendedAt(Instant suspendedAt) { this.suspendedAt = suspendedAt; }

    public String getSuspendedByName() { return suspendedByName; }
    public void setSuspendedByName(String suspendedByName) { this.suspendedByName = suspendedByName; }

    public String getSuspensionReason() { return suspensionReason; }
    public void setSuspensionReason(String suspensionReason) { this.suspensionReason = suspensionReason; }

    public Instant getReactivatedAt() { return reactivatedAt; }
    public void setReactivatedAt(Instant reactivatedAt) { this.reactivatedAt = reactivatedAt; }

    public String getReactivatedByName() { return reactivatedByName; }
    public void setReactivatedByName(String reactivatedByName) { this.reactivatedByName = reactivatedByName; }

    public String getReactivationReason() { return reactivationReason; }
    public void setReactivationReason(String reactivationReason) { this.reactivationReason = reactivationReason; }
}
