package com.ulo.lifecycle;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Persistent idempotency and scheduling record for one lifecycle request generation window.
 */
@Entity
@Table(name = "scheduled_request_windows")
public class ScheduledRequestWindow {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "window_key", nullable = false, unique = true, length = 64)
    private String windowKey;

    @Column(name = "scheduled_execute_at", nullable = false)
    private Instant scheduledExecuteAt;

    @Column(name = "status", nullable = false, length = 24)
    private String status;

    @Column(name = "window_bucket", length = 48)
    private String windowBucket;

    @Column(name = "slot_index", nullable = false)
    private int slotIndex = 0;

    @Column(name = "target_slots", nullable = false)
    private int targetSlots = 1;

    @Column(name = "selected_employee_id")
    private Long selectedEmployeeId;

    @Column(name = "selected_trigger", length = 24)
    private String selectedTrigger;

    @Column(name = "approval_request_id")
    private Long approvalRequestId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "executed_at")
    private Instant executedAt;

    @Column(name = "notes", length = 500)
    private String notes;

    public Long getId() {
        return id;
    }

    public String getWindowKey() {
        return windowKey;
    }

    public void setWindowKey(String windowKey) {
        this.windowKey = windowKey;
    }

    public Instant getScheduledExecuteAt() {
        return scheduledExecuteAt;
    }

    public void setScheduledExecuteAt(Instant scheduledExecuteAt) {
        this.scheduledExecuteAt = scheduledExecuteAt;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getWindowBucket() {
        return windowBucket;
    }

    public void setWindowBucket(String windowBucket) {
        this.windowBucket = windowBucket;
    }

    public int getSlotIndex() {
        return slotIndex;
    }

    public void setSlotIndex(int slotIndex) {
        this.slotIndex = slotIndex;
    }

    public int getTargetSlots() {
        return targetSlots;
    }

    public void setTargetSlots(int targetSlots) {
        this.targetSlots = targetSlots;
    }

    public Long getSelectedEmployeeId() {
        return selectedEmployeeId;
    }

    public void setSelectedEmployeeId(Long selectedEmployeeId) {
        this.selectedEmployeeId = selectedEmployeeId;
    }

    public String getSelectedTrigger() {
        return selectedTrigger;
    }

    public void setSelectedTrigger(String selectedTrigger) {
        this.selectedTrigger = selectedTrigger;
    }

    public Long getApprovalRequestId() {
        return approvalRequestId;
    }

    public void setApprovalRequestId(Long approvalRequestId) {
        this.approvalRequestId = approvalRequestId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getExecutedAt() {
        return executedAt;
    }

    public void setExecutedAt(Instant executedAt) {
        this.executedAt = executedAt;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
