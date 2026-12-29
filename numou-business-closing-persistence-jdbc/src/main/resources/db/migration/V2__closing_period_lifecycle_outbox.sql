CREATE TABLE business_closing_outbox (
    event_id UUID NOT NULL PRIMARY KEY,
    tenant_id VARCHAR(200) NOT NULL,
    aggregate_type VARCHAR(80) NOT NULL,
    aggregate_id UUID NOT NULL,
    aggregate_revision BIGINT NOT NULL,
    event_type VARCHAR(160) NOT NULL,
    schema_version INTEGER NOT NULL,
    occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
    actor_reference VARCHAR(300) NOT NULL,
    correlation_id VARCHAR(200) NOT NULL,
    causation_id VARCHAR(200) NOT NULL,
    payload TEXT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at TIMESTAMP WITH TIME ZONE NULL,
    attempts INTEGER NOT NULL DEFAULT 0,
    CHECK (aggregate_revision > 0),
    CHECK (schema_version > 0),
    CHECK (attempts >= 0),
    UNIQUE (tenant_id, aggregate_type, aggregate_id, aggregate_revision, event_type)
);

CREATE INDEX idx_business_closing_outbox_unpublished
    ON business_closing_outbox (created_at, event_id)
    WHERE published_at IS NULL;
