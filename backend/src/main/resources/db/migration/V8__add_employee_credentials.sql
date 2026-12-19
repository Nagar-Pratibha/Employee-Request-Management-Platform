-- =========================================
-- Authentication support.
-- The design document does not define where login credentials live.
-- A nullable password hash column is added to employees (no new table),
-- keeping the nine-table MVP model intact. When SSO is introduced this
-- column can be dropped in favour of an identity-provider mapping.
-- Only BCrypt hashes are ever stored here.
-- =========================================
ALTER TABLE employees
    ADD COLUMN password_hash VARCHAR(100);
