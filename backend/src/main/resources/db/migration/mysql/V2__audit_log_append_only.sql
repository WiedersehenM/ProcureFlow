-- Audit records are append-only at the database level for the MySQL deployment.
-- Application code never exposes UPDATE/DELETE for audit_log, and these triggers enforce the same rule
-- even if a bug or ad-hoc SQL tries to rewrite history.
CREATE TRIGGER trg_audit_log_no_update
BEFORE UPDATE ON audit_log
FOR EACH ROW
SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'audit_log is append-only; UPDATE is not allowed';

CREATE TRIGGER trg_audit_log_no_delete
BEFORE DELETE ON audit_log
FOR EACH ROW
SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'audit_log is append-only; DELETE is not allowed';
