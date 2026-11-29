CREATE TABLE audit_logs (
    seq BIGINT AUTO_INCREMENT PRIMARY KEY,
    actor VARCHAR(255) NOT NULL,
    action VARCHAR(100) NOT NULL,
    entity_type VARCHAR(64) NOT NULL,
    entity_id VARCHAR(64) NOT NULL,
    payload_json LONGTEXT NOT NULL,
    prev_hash VARCHAR(64) NOT NULL,
    hash VARCHAR(64) NOT NULL,
    created_at DATETIME(6) NOT NULL
);

INSERT INTO audit_logs (seq, actor, action, entity_type, entity_id, payload_json, prev_hash, hash, created_at)
VALUES (
    1,
    'SYSTEM',
    'GENESIS',
    'SYSTEM',
    '0',
    '{"event":"genesis","version":"1.0"}',
    '0000000000000000000000000000000000000000000000000000000000000000',
    'e2dda1cb626ea531659260d19449058e0b67d24ff0cca4d11b3642795842dc0c',
    '2026-01-01 00:00:00.000000'
);
