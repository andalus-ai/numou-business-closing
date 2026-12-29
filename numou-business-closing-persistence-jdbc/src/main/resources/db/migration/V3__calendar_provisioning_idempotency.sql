CREATE TABLE business_closing_idempotency (
    tenant_id VARCHAR(200) NOT NULL,
    operation VARCHAR(160) NOT NULL,
    idempotency_key VARCHAR(300) NOT NULL,
    request_fingerprint VARCHAR(512) NOT NULL,
    result_period_id UUID NOT NULL,
    result_status VARCHAR(30) NOT NULL,
    result_revision BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, operation, idempotency_key),
    CHECK (result_revision >= 0),
    CHECK (result_status IN ('SCHEDULED', 'OPEN', 'CUT_OFF', 'RECONCILING',
                             'UNDER_REVIEW', 'APPROVED', 'FINALIZED', 'CANCELLED'))
);

CREATE INDEX idx_business_closing_idempotency_created
    ON business_closing_idempotency (created_at);
