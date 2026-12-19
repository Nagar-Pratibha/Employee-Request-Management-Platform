-- =========================================
-- 5. APPROVAL HISTORY
-- =========================================
CREATE TABLE approval_history (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    request_id BIGINT NOT NULL UNIQUE
        REFERENCES employee_requests(id),

    approver_id BIGINT NOT NULL REFERENCES employees(id),

    decision VARCHAR(30) NOT NULL,
    comments TEXT,

    decided_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_approval_decision
        CHECK (decision IN ('APPROVED', 'REJECTED'))
);

CREATE INDEX idx_approval_history_approver
    ON approval_history(approver_id, decided_at DESC);
