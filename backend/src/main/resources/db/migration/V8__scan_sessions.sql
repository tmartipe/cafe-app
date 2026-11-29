-- Feature 02 · Tarjeta de puntos (SCRUM-71): sesiones de escaneo del socio en caja y saldo de puntos.

-- PTS-R3–R5: el staff identifica al socio (QR o número tipeado) y opera durante 5 minutos.
CREATE TABLE member_scan_session (
    id          UUID        PRIMARY KEY,                                  -- UUIDv7
    member_id   UUID        NOT NULL REFERENCES app_user (id),
    staff_id    UUID        NOT NULL REFERENCES app_user (id),
    method      TEXT        NOT NULL CHECK (method IN ('QR', 'MANUAL')),
    totp_step   BIGINT,                                                   -- paso del TOTP aceptado (solo QR)
    created_at  TIMESTAMPTZ NOT NULL,
    expires_at  TIMESTAMPTZ NOT NULL,
    CHECK ((method = 'QR') = (totp_step IS NOT NULL)),
    UNIQUE (member_id, totp_step)                                         -- PTS-R4: un código abre una sola sesión
);
CREATE INDEX member_scan_session_staff_idx ON member_scan_session (staff_id, created_at);

-- Saldo de puntos por socio. El ledger append-only y su escritura llegan con SCRUM-66; acá solo se lee.
CREATE TABLE points_balance (
    member_id        UUID        PRIMARY KEY REFERENCES app_user (id),
    balance          INT         NOT NULL CHECK (balance >= 0),
    last_activity_at TIMESTAMPTZ NOT NULL,
    version          BIGINT      NOT NULL DEFAULT 0
);
