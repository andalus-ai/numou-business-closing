-- Supports the NOT EXISTS predecessor check used for per-aggregate ordering.
CREATE INDEX idx_business_closing_outbox_aggregate_order
    ON business_closing_outbox
       (tenant_id, aggregate_type, aggregate_id, aggregate_revision, created_at, event_id)
    WHERE published_at IS NULL;
