-- Identidad, sesiones y perfiles (SCRUM-36). Diseño: specs/features/01-auth-profiles/design.md.

-- Número de socio visible ("Socio #10234"); también es el código corto de respaldo (architecture.md §4).
CREATE SEQUENCE member_number_seq START WITH 10000;

CREATE TABLE app_user (
    id                   UUID        PRIMARY KEY,                     -- UUIDv7
    member_number        BIGINT      NOT NULL UNIQUE DEFAULT nextval('member_number_seq'),
    email                CITEXT      NOT NULL UNIQUE,
    email_verified       BOOLEAN     NOT NULL DEFAULT FALSE,
    password_hash        TEXT,                                        -- NULL si solo usa login social
    role                 TEXT        NOT NULL CHECK (role IN ('CUSTOMER', 'STAFF', 'MANAGER', 'ADMIN')),
    status               TEXT        NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'DISABLED', 'DELETED')),
    must_change_password BOOLEAN     NOT NULL DEFAULT FALSE,          -- AUTH-R20/R22
    terms_version        TEXT,                                        -- AUTH-R1 (solo CUSTOMER)
    terms_accepted_at    TIMESTAMPTZ,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at           TIMESTAMPTZ
);
ALTER SEQUENCE member_number_seq OWNED BY app_user.member_number;

-- Proveedores de login social vinculados (AUTH-R3).
CREATE TABLE auth_identity (
    provider TEXT NOT NULL CHECK (provider IN ('GOOGLE', 'APPLE')),
    subject  TEXT NOT NULL,                                           -- "sub" del id_token
    user_id  UUID NOT NULL REFERENCES app_user (id),
    PRIMARY KEY (provider, subject)
);
CREATE INDEX auth_identity_user_idx ON auth_identity (user_id);

-- Una fila por refresh token emitido. Rotar crea una fila nueva de la misma familia (AUTH-R6).
CREATE TABLE device_session (
    id                UUID        PRIMARY KEY,
    user_id           UUID        NOT NULL REFERENCES app_user (id),
    client            TEXT        NOT NULL CHECK (client IN ('MOBILE', 'ADMIN')),
    platform          TEXT        CHECK (platform IN ('android', 'ios')),   -- solo MOBILE
    installation_id   UUID,                                                -- AUTH-R25, solo MOBILE
    device_model      TEXT,                                                -- informativo
    refresh_hash      CHAR(64)    NOT NULL UNIQUE,                         -- SHA-256 del refresh token
    token_family      UUID        NOT NULL,
    member_secret_enc BYTEA,                                               -- AES-256-GCM (solo MOBILE + CUSTOMER)
    created_at        TIMESTAMPTZ NOT NULL,
    last_used_at      TIMESTAMPTZ NOT NULL,
    expires_at        TIMESTAMPTZ NOT NULL,
    revoked_at        TIMESTAMPTZ,
    revoked_reason    TEXT        CHECK (revoked_reason IN ('ROTATED', 'REUSE_DETECTED', 'REPLACED', 'LOGOUT')),
    -- Sesión que la reemplazó al rotar. Diferida: al rotar se marca la vieja antes de insertar la nueva,
    -- porque el índice único por instalación no admite dos sesiones activas a la vez.
    replaced_by       UUID        REFERENCES device_session (id) DEFERRABLE INITIALLY DEFERRED,
    CHECK ((revoked_at IS NULL) = (revoked_reason IS NULL))
);
-- AUTH-R25: una sesión activa por usuario e instalación.
CREATE UNIQUE INDEX device_session_active_installation_idx
    ON device_session (user_id, installation_id)
    WHERE revoked_at IS NULL AND installation_id IS NOT NULL;
CREATE INDEX device_session_family_idx ON device_session (token_family);
CREATE INDEX device_session_user_idx ON device_session (user_id);

-- Códigos de 6 dígitos para verificar el email y recuperar la contraseña (AUTH-R2, R9).
CREATE TABLE verification_code (
    id          UUID        PRIMARY KEY,
    user_id     UUID        NOT NULL REFERENCES app_user (id),
    purpose     TEXT        NOT NULL CHECK (purpose IN ('VERIFY_EMAIL', 'RESET_PASSWORD')),
    code_hash   TEXT        NOT NULL,                                 -- HMAC-SHA256(code, pepper)
    attempts    INTEGER     NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    expires_at  TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL
);
-- Un código vigente por usuario y propósito.
CREATE UNIQUE INDEX verification_code_active_idx
    ON verification_code (user_id, purpose)
    WHERE consumed_at IS NULL;

-- Perfil de socios y staff (el staff también tiene first_name, AUTH-R20).
CREATE TABLE profile (
    user_id           UUID        PRIMARY KEY REFERENCES app_user (id),
    first_name        TEXT        NOT NULL,
    last_name         TEXT,
    phone             TEXT,
    birth_date        DATE,
    birth_date_locked BOOLEAN     NOT NULL DEFAULT FALSE,
    favorite_drink    TEXT,
    avatar_key        TEXT,                                           -- clave en object storage
    updated_at        TIMESTAMPTZ NOT NULL
);
