-- V1__create_payments_table.sql
-- Initial schema for the payments service

CREATE TABLE IF NOT EXISTS payments (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    idempotency_key         UUID        NOT NULL UNIQUE,
    source_account_id       UUID        NOT NULL,
    destination_account_id  UUID        NOT NULL,
    amount                  NUMERIC(19, 4) NOT NULL CHECK (amount > 0),
    currency                CHAR(3)     NOT NULL,
    reference               VARCHAR(255),
    status                  VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    failure_reason          TEXT,
    version                 BIGINT      NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Idempotency lookups
CREATE UNIQUE INDEX IF NOT EXISTS idx_payments_idempotency_key
    ON payments (idempotency_key);

-- Query by source account
CREATE INDEX IF NOT EXISTS idx_payments_source_account
    ON payments (source_account_id);

-- Filter by status (e.g. PENDING payments for retry jobs)
CREATE INDEX IF NOT EXISTS idx_payments_status
    ON payments (status);

-- Composite index for common query pattern: account + status
CREATE INDEX IF NOT EXISTS idx_payments_account_status
    ON payments (source_account_id, status);

COMMENT ON TABLE payments IS 'Core payment records managed by payment-service';
COMMENT ON COLUMN payments.idempotency_key IS 'Client-supplied key for deduplication — safe retries';
COMMENT ON COLUMN payments.version IS 'Optimistic locking version counter';
