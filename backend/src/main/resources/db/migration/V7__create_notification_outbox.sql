-- =========================================
-- 8. NOTIFICATION OUTBOX
-- =========================================
CREATE TABLE notification_outbox (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    event_type VARCHAR(100) NOT NULL,
    payload JSONB NOT NULL,

    delivery_status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    retry_count INT NOT NULL DEFAULT 0,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    processed_at TIMESTAMPTZ,

    CONSTRAINT chk_outbox_status
        CHECK (delivery_status IN (
            'PENDING',
            'PROCESSING',
            'SENT',
            'FAILED'
        )),

    CONSTRAINT chk_outbox_retry_count
        CHECK (retry_count >= 0)
);

CREATE INDEX idx_outbox_pending
    ON notification_outbox(created_at)
    WHERE delivery_status = 'PENDING';
