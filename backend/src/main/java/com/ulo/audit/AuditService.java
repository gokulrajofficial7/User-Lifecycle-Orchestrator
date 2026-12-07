package com.ulo.audit;

import com.ulo.common.dto.PagedResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;
    private final CanonicalJsonSerializer canonicalJsonSerializer;

    public AuditService(AuditLogRepository auditLogRepository,
                        CanonicalJsonSerializer canonicalJsonSerializer) {
        this.auditLogRepository = auditLogRepository;
        this.canonicalJsonSerializer = canonicalJsonSerializer;
    }

    @Transactional
    public AuditLog record(String actor, String action, String entityType, String entityId, Object payload) {
        return appendEntry(actor, action, entityType, entityId, payload);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditLog recordInNewTransaction(String actor, String action, String entityType, String entityId, Object payload) {
        return appendEntry(actor, action, entityType, entityId, payload);
    }

    private AuditLog appendEntry(String actor, String action, String entityType, String entityId, Object payload) {
        String prevHash = auditLogRepository.findLatestForUpdate()
                .map(AuditLog::getHash)
                .orElse(AuditHashUtil.GENESIS_PREV_HASH);

        String canonicalPayload = canonicalJsonSerializer.serialize(payload);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        String hash = AuditHashUtil.computeHash(prevHash, canonicalPayload, now);

        AuditLog entry = new AuditLog();
        entry.setActor(actor);
        entry.setAction(action);
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        entry.setPayloadJson(canonicalPayload);
        entry.setPrevHash(prevHash);
        entry.setHash(hash);
        entry.setCreatedAt(now);

        return auditLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public AuditVerificationResponse verifyChain() {
        List<AuditLog> entries = auditLogRepository.findAllByOrderBySeqAsc();
        if (entries.isEmpty()) {
            return new AuditVerificationResponse(false, 0, null, "Audit log is empty (missing genesis row)");
        }

        String expectedPrevHash = AuditHashUtil.GENESIS_PREV_HASH;
        for (AuditLog entry : entries) {
            if (!expectedPrevHash.equals(entry.getPrevHash())) {
                return new AuditVerificationResponse(
                        false,
                        entries.size(),
                        entry.getSeq(),
                        "Broken prevHash link at seq=" + entry.getSeq()
                );
            }

            String expectedHash = AuditHashUtil.computeHash(
                    entry.getPrevHash(),
                    entry.getPayloadJson(),
                    entry.getCreatedAt()
            );
            if (!expectedHash.equals(entry.getHash())) {
                return new AuditVerificationResponse(
                        false,
                        entries.size(),
                        entry.getSeq(),
                        "Hash mismatch at seq=" + entry.getSeq()
                );
            }

            expectedPrevHash = entry.getHash();
        }

        return new AuditVerificationResponse(
                true,
                entries.size(),
                null,
                "Audit hash chain verified across " + entries.size() + " entries"
        );
    }

    @Transactional(readOnly = true)
    public PagedResponse<AuditLogResponse> listLogs(String action, String search, Pageable pageable) {
        String normalizedAction = (action == null || action.isBlank()) ? null : action.trim();
        String normalizedSearch = (search == null || search.isBlank()) ? null : search.trim();
        Page<AuditLogResponse> page = auditLogRepository
                .searchLogs(normalizedAction, normalizedSearch, pageable)
                .map(AuditLogResponse::from);
        return PagedResponse.from(page);
    }
}
