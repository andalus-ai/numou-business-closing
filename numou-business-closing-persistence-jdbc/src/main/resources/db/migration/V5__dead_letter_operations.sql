ALTER TABLE business_closing_outbox
    ADD COLUMN replay_count INTEGER NOT NULL DEFAULT 0,
    ADD CONSTRAINT chk_business_closing_outbox_replay_count CHECK (replay_count >= 0);

CREATE TABLE business_closing_outbox_replay_audit (
    audit_id UUID NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id UUID NOT NULL,
    tenant_id VARCHAR(200) NOT NULL,
    replay_count INTEGER NOT NULL,
    actor_reference VARCHAR(300) NOT NULL,
    reason VARCHAR(1000) NOT NULL,
    previous_attempts INTEGER NOT NULL,
    requested_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CHECK (replay_count > 0),
    CHECK (previous_attempts > 0),
    UNIQUE (tenant_id, event_id, replay_count),
    FOREIGN KEY (event_id) REFERENCES business_closing_outbox (event_id)
);

CREATE INDEX idx_business_closing_outbox_dead_letter
    ON business_closing_outbox (tenant_id, dead_lettered_at DESC, event_id)
    WHERE dead_lettered_at IS NOT NULL AND published_at IS NULL;
