ALTER TABLE business_closing_outbox
    ADD COLUMN available_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN lease_token UUID NULL,
    ADD COLUMN leased_by VARCHAR(200) NULL,
    ADD COLUMN lease_until TIMESTAMP WITH TIME ZONE NULL,
    ADD COLUMN last_error VARCHAR(2000) NULL,
    ADD COLUMN dead_lettered_at TIMESTAMP WITH TIME ZONE NULL;

ALTER TABLE business_closing_outbox
    ADD CONSTRAINT chk_business_closing_outbox_lease
        CHECK ((lease_token IS NULL AND leased_by IS NULL AND lease_until IS NULL)
            OR (lease_token IS NOT NULL AND leased_by IS NOT NULL AND lease_until IS NOT NULL));

CREATE INDEX idx_business_closing_outbox_claimable
    ON business_closing_outbox (available_at, created_at, event_id)
    WHERE published_at IS NULL AND dead_lettered_at IS NULL;
