package com.ulo.lifecycle;

public enum HrEventStatus {
    RECEIVED,
    VALIDATED,
    PROCESSING,
    PROCESSED,
    REJECTED,
    QUARANTINED,
    FAILED_RETRYABLE,
    FAILED_PERMANENT
}
