-- AUTH-R23 (SCRUM-58): una sesión de staff sin uso durante 12 h se revoca al intentar refrescarla.
ALTER TABLE device_session DROP CONSTRAINT device_session_revoked_reason_check;
ALTER TABLE device_session ADD CONSTRAINT device_session_revoked_reason_check
    CHECK (revoked_reason IN ('ROTATED', 'REUSE_DETECTED', 'REPLACED', 'LOGOUT', 'ACCOUNT_CLAIMED', 'PASSWORD_RESET',
                              'IDLE_TIMEOUT'));
