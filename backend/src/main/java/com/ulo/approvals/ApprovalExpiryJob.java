package com.ulo.approvals;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Periodically marks overdue pending approval requests as EXPIRED (48-hour SLA).
 */
@Component
public class ApprovalExpiryJob {

    private final ApprovalService approvalService;

    public ApprovalExpiryJob(ApprovalService approvalService) {
        this.approvalService = approvalService;
    }

    @Scheduled(fixedDelayString = "${ulo.approvals.expiry-poll-ms:60000}")
    public void expireOverdue() {
        approvalService.expireOverduePendingRequests(Instant.now());
    }
}
