-- =========================================
-- 6. NOTIFICATIONS
-- =========================================
CREATE TABLE notifications (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    user_id BIGINT NOT NULL REFERENCES employees(id),
    request_id BIGINT REFERENCES employee_requests(id),

    message TEXT NOT NULL,
    notification_type VARCHAR(50) NOT NULL,

    is_read BOOLEAN NOT NULL DEFAULT FALSE,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_notifications_user
    ON notifications(user_id, is_read, created_at DESC);
