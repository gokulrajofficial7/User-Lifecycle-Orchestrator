package com.ulo.provisioning;

public enum ProvisioningTaskStatus {
    PENDING,
    RUNNING,
    DONE,
    FAILED_RETRYING,
    DEAD,
    CANCELLED
}
