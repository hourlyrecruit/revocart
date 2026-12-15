-- ============================================================================
-- Module 01: Identity & Access Management - Immutable Security Audit Trail
-- Audit rows describe security history and must never be changed or removed.
-- ============================================================================

CREATE OR REPLACE FUNCTION reject_identity_audit_log_mutation()
    RETURNS TRIGGER AS
$$
BEGIN
    RAISE EXCEPTION 'identity_audit_logs is append-only; % is not permitted', TG_OP;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_identity_audit_logs_append_only
    BEFORE UPDATE OR DELETE
    ON identity_audit_logs
    FOR EACH ROW
EXECUTE FUNCTION reject_identity_audit_log_mutation();
