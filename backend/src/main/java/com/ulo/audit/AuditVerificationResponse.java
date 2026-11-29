package com.ulo.audit;

public record AuditVerificationResponse(
        boolean valid,
        long totalEntries,
        Long firstBrokenSeq,
        String message
) {
}
