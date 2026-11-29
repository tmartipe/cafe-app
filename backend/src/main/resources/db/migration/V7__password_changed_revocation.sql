-- AUTH-R10 (SCRUM-61): al cambiar la contraseña se revocan las demás sesiones del usuario.
ALTER TABLE device_session DROP CONSTRAINT device_session_revoked_reason_check;
ALTER TABLE device_session ADD CONSTRAINT device_session_revoked_reason_check
    CHECK (revoked_reason IN ('ROTATED', 'REUSE_DETECTED', 'REPLACED', 'LOGOUT', 'ACCOUNT_CLAIMED', 'PASSWORD_RESET',
                              'IDLE_TIMEOUT', 'PASSWORD_CHANGED'));
