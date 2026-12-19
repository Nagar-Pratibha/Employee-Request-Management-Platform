-- =========================================
-- Integrity protection (Design doc 5.6, 5.8, 15.7)
-- approval_history and audit_logs are append-only. Any UPDATE or DELETE
-- issued through normal database access is rejected, so decisions and audit
-- records cannot be silently changed or removed.
-- =========================================
CREATE OR REPLACE FUNCTION prevent_append_only_modification()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'Table % is append-only; % is not permitted', TG_TABLE_NAME, TG_OP
        USING ERRCODE = 'insufficient_privilege';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_audit_logs_append_only
    BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW EXECUTE FUNCTION prevent_append_only_modification();

CREATE TRIGGER trg_approval_history_append_only
    BEFORE UPDATE OR DELETE ON approval_history
    FOR EACH ROW EXECUTE FUNCTION prevent_append_only_modification();
