-- =========================================
-- 3. REQUEST TYPES
-- =========================================
CREATE TABLE request_types (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code VARCHAR(30) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE
);

INSERT INTO request_types (code, name) VALUES
('LEAVE', 'Leave'),
('WFH', 'Work From Home');
