-- Append-only audit trail for authentication, authorization denials and mutating API actions.
CREATE TABLE IF NOT EXISTS audit_event (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    occurred_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    actor_user_id BIGINT NULL,
    actor_email VARCHAR(255) NULL,
    business_id BIGINT NULL,
    store_id BIGINT NULL,
    action VARCHAR(64) NOT NULL,
    resource_type VARCHAR(64) NULL,
    resource_id VARCHAR(64) NULL,
    http_method VARCHAR(16) NULL,
    path VARCHAR(255) NULL,
    status_code INT NULL,
    outcome VARCHAR(16) NOT NULL,
    detail VARCHAR(1024) NULL,
    request_id VARCHAR(64) NULL,
    KEY idx_audit_occurred (occurred_at),
    KEY idx_audit_business (business_id, occurred_at),
    KEY idx_audit_actor (actor_user_id, occurred_at),
    KEY idx_audit_action (action, occurred_at)
);
