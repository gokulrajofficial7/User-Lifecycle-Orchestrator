package com.ulo.residue;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "ulo.provisioning.worker-enabled", havingValue = "true")
public class ReconciliationJob {

    private final ReconciliationService reconciliationService;

    public ReconciliationJob(ReconciliationService reconciliationService) {
        this.reconciliationService = reconciliationService;
    }

    @Scheduled(fixedDelayString = "${ulo.reconciliation.poll-ms:300000}")
    public void runScheduledReconciliation() {
        reconciliationService.runReconciliation("SCHEDULED", "system:reconciliation-job");
    }
}
