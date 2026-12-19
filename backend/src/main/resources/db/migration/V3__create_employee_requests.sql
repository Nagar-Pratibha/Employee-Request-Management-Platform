-- =========================================
-- 4. EMPLOYEE REQUESTS
-- =========================================
CREATE TABLE employee_requests (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    employee_id BIGINT NOT NULL REFERENCES employees(id),
    request_type_id BIGINT NOT NULL REFERENCES request_types(id),

    assigned_approver_id BIGINT NOT NULL REFERENCES employees(id),

    start_date DATE NOT NULL,
    end_date DATE NOT NULL,

    reason TEXT,

    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',

    version BIGINT NOT NULL DEFAULT 0,

    submitted_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_request_dates
        CHECK (end_date >= start_date),

    CONSTRAINT chk_request_status
        CHECK (status IN (
            'PENDING',
            'APPROVED',
            'REJECTED',
            'CANCELLED'
        )),

    CONSTRAINT chk_request_not_self_approved
        CHECK (employee_id <> assigned_approver_id)
);

CREATE INDEX idx_requests_employee
    ON employee_requests(employee_id, submitted_at DESC);

CREATE INDEX idx_requests_approver_status
    ON employee_requests(assigned_approver_id, status);

CREATE INDEX idx_requests_dates
    ON employee_requests(start_date, end_date);
