-- AUTH-R3 (SCRUM-47): al vincular Google a una cuenta con email sin verificar se revocan todas sus
-- sesiones, porque nadie había demostrado ser dueño del email.
ALTER TABLE device_session DROP CONSTRAINT device_session_revoked_reason_check;
ALTER TABLE device_session ADD CONSTRAINT device_session_revoked_reason_check
    CHECK (revoked_reason IN ('ROTATED', 'REUSE_DETECTED', 'REPLACED', 'LOGOUT', 'ACCOUNT_CLAIMED'));
