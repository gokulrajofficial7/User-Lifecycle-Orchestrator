package com.ulo.provisioning;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Background outbox worker polling for due provisioning and revocation tasks.
 * Default polling interval: 10 seconds (ulo.provisioning.worker-poll-ms).
 */
@Component
@ConditionalOnProperty(name = "ulo.provisioning.worker-enabled", havingValue = "true")
public class ProvisioningWorkerJob {

    private final ProvisioningService provisioningService;

    public ProvisioningWorkerJob(ProvisioningService provisioningService) {
        this.provisioningService = provisioningService;
    }

    @Scheduled(fixedDelayString = "${ulo.provisioning.worker-poll-ms:10000}")
    public void runDue() {
        provisioningService.runDueTasks(20, "outbox-worker");
    }
}
