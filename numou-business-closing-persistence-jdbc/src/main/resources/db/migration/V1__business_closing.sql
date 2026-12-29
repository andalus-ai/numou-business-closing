CREATE TABLE closing_calendar (
    tenant_id VARCHAR(200) NOT NULL,
    calendar_id UUID NOT NULL,
    business_reference VARCHAR(300) NOT NULL,
    name VARCHAR(300) NOT NULL,
    current_schedule_revision INTEGER NOT NULL,
    storage_revision BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (tenant_id, calendar_id),
    CHECK (current_schedule_revision > 0),
    CHECK (storage_revision >= 0)
);

CREATE TABLE closing_calendar_revision (
    tenant_id VARCHAR(200) NOT NULL,
    calendar_id UUID NOT NULL,
    schedule_revision INTEGER NOT NULL,
    cadence VARCHAR(20) NOT NULL,
    anchor_date DATE NOT NULL,
    time_zone VARCHAR(100) NOT NULL,
    effective_from DATE NOT NULL,
    PRIMARY KEY (tenant_id, calendar_id, schedule_revision),
    FOREIGN KEY (tenant_id, calendar_id)
        REFERENCES closing_calendar (tenant_id, calendar_id),
    CHECK (schedule_revision > 0),
    CHECK (cadence IN ('WEEKLY', 'MONTHLY', 'QUARTERLY', 'YEARLY')),
    CHECK (effective_from >= anchor_date)
);

CREATE TABLE closing_period (
    period_id UUID NOT NULL PRIMARY KEY,
    tenant_id VARCHAR(200) NOT NULL,
    business_reference VARCHAR(300) NOT NULL,
    calendar_id VARCHAR(200) NOT NULL,
    calendar_revision INTEGER NOT NULL,
    starts_on DATE NOT NULL,
    ends_before DATE NOT NULL,
    time_zone VARCHAR(100) NOT NULL,
    status VARCHAR(30) NOT NULL,
    aggregate_revision BIGINT NOT NULL DEFAULT 0,
    UNIQUE (tenant_id, calendar_id, calendar_revision, starts_on),
    CHECK (calendar_revision > 0),
    CHECK (starts_on < ends_before),
    CHECK (status IN ('SCHEDULED', 'OPEN', 'CUT_OFF', 'RECONCILING', 'UNDER_REVIEW', 'APPROVED', 'FINALIZED', 'CANCELLED'))
);

CREATE INDEX idx_closing_period_business_interval
    ON closing_period (tenant_id, business_reference, starts_on, ends_before);
