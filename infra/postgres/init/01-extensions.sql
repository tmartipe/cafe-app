-- Se ejecuta solo la primera vez que se crea el volumen de datos.
-- citext: emails case-insensitive (ver features/01-auth-profiles/design.md).
CREATE EXTENSION IF NOT EXISTS citext;
