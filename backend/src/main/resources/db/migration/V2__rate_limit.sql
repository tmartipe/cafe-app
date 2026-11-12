-- Contadores de rate limiting (SCRUM-26). Ventana fija por clave.
-- bucket_key es el SHA-256 de la clave lógica (ej. "login:<email>|<ip>"): no se guardan emails ni IPs (P7).
CREATE TABLE rate_limit_counter (
    bucket_key   CHAR(64)    PRIMARY KEY,
    window_start TIMESTAMPTZ NOT NULL,
    hits         INTEGER     NOT NULL CHECK (hits > 0)
);

CREATE INDEX rate_limit_counter_window_start_idx ON rate_limit_counter (window_start);
