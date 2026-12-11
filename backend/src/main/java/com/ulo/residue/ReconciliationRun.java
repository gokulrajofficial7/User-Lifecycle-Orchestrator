package com.ulo.residue;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "reconciliation_runs")
public class ReconciliationRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "run_type", nullable = false, length = 32)
    private String runType;

    @Column(name = "expired_leases_recovered", nullable = false)
    private int expiredLeasesRecovered = 0;

    @Column(name = "pending_grants_checked", nullable = false)
    private int pendingGrantsChecked = 0;

    @Column(name = "employees_finalized", nullable = false)
    private int employeesFinalized = 0;

    @Column(name = "residue_findings_created", nullable = false)
    private int residueFindingsCreated = 0;

    @Column(name = "incomplete_scans", nullable = false)
    private int incompleteScans = 0;

    @Column(length = 500)
    private String summary;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "completed_at", nullable = false)
    private Instant completedAt;

    public Long getId() { return id; }
    public String getRunType() { return runType; }
    public void setRunType(String runType) { this.runType = runType; }
    public int getExpiredLeasesRecovered() { return expiredLeasesRecovered; }
    public void setExpiredLeasesRecovered(int expiredLeasesRecovered) { this.expiredLeasesRecovered = expiredLeasesRecovered; }
    public int getPendingGrantsChecked() { return pendingGrantsChecked; }
    public void setPendingGrantsChecked(int pendingGrantsChecked) { this.pendingGrantsChecked = pendingGrantsChecked; }
    public int getEmployeesFinalized() { return employeesFinalized; }
    public void setEmployeesFinalized(int employeesFinalized) { this.employeesFinalized = employeesFinalized; }
    public int getResidueFindingsCreated() { return residueFindingsCreated; }
    public void setResidueFindingsCreated(int residueFindingsCreated) { this.residueFindingsCreated = residueFindingsCreated; }
    public int getIncompleteScans() { return incompleteScans; }
    public void setIncompleteScans(int incompleteScans) { this.incompleteScans = incompleteScans; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
}
