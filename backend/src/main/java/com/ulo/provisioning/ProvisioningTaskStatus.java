package com.ulo.provisioning;

public enum ProvisioningTaskStatus {
    PENDING,
    RUNNING,
    AWAITING_USER,
    DONE,
    FAILED_RETRYING,
    DEAD,
    CANCELLED
}
