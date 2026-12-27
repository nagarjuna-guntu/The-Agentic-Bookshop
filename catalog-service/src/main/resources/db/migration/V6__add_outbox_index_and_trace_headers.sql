ALTER TABLE outbox_event
    ADD COLUMN IF NOT EXISTS traceparent VARCHAR(128),
    ADD COLUMN IF NOT EXISTS source_service VARCHAR(100);

CREATE INDEX IF NOT EXISTS idx_outbox_event_occurred_at
    ON outbox_event (occurred_at);