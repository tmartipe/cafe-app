-- Extensiones que usan las migraciones de las features.
-- citext: emails case-insensitive (specs/features/01-auth-profiles/design.md).
CREATE EXTENSION IF NOT EXISTS citext;
