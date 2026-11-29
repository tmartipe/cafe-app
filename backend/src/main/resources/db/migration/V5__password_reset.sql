-- AUTH-R9/R10 (SCRUM-50): recuperación de contraseña.

-- Cada resetToken (JWT de 10 min) se puede usar una sola vez: se guarda su jti al emitirlo y se marca al usarlo.
CREATE TABLE password_reset_token (
    jti        UUID        PRIMARY KEY,
    user_id    UUID        NOT NULL REFERENCES app_user (id),
    expires_at TIMESTAMPTZ NOT NULL,
    used_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX password_reset_token_user_idx ON password_reset_token (user_id);

-- AUTH-R10: definir la contraseña con la recuperación revoca todas las sesiones.
ALTER TABLE device_session DROP CONSTRAINT device_session_revoked_reason_check;
ALTER TABLE device_session ADD CONSTRAINT device_session_revoked_reason_check
    CHECK (revoked_reason IN ('ROTATED', 'REUSE_DETECTED', 'REPLACED', 'LOGOUT', 'ACCOUNT_CLAIMED', 'PASSWORD_RESET'));
