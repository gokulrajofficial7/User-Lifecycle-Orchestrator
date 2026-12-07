package com.ulo.audit;

import java.time.Instant;

public record AuditLogResponse(
        Long seq,
        String actor,
        String action,
        String entityType,
        String entityId,
        String payloadJson,
        String prevHash,
        String hash,
        Instant createdAt
) {
    public static AuditLogResponse from(AuditLog entry) {
        return new AuditLogResponse(
                entry.getSeq(),
                entry.getActor(),
                entry.getAction(),
                entry.getEntityType(),
                entry.getEntityId(),
                entry.getPayloadJson(),
                entry.getPrevHash(),
                entry.getHash(),
                entry.getCreatedAt()
        );
    }
}
