-- Feature 02 · Tarjeta de puntos (SCRUM-74): el código de caja de 8 dígitos reemplaza al número de socio.
-- PTS-R5, R5c: ya no existe la sesión MANUAL; toda sesión se abre con un código (QR o código de caja) y su paso.

-- Las sesiones MANUAL solo existieron en desarrollo (la rama de SCRUM-71 no llegó a producción) y duran 5 minutos.
DELETE FROM member_scan_session WHERE method = 'MANUAL';

ALTER TABLE member_scan_session DROP CONSTRAINT member_scan_session_check;                  -- (method = 'QR') = (totp_step IS NOT NULL)
ALTER TABLE member_scan_session DROP CONSTRAINT member_scan_session_method_check;
ALTER TABLE member_scan_session DROP CONSTRAINT member_scan_session_member_id_totp_step_key;

ALTER TABLE member_scan_session RENAME COLUMN totp_step TO code_step;                       -- 30 s (QR) o 180 s (CODE)
ALTER TABLE member_scan_session ALTER COLUMN code_step SET NOT NULL;
ALTER TABLE member_scan_session ADD CONSTRAINT member_scan_session_method_check CHECK (method IN ('QR', 'CODE'));
-- PTS-R4: cada código (QR o de caja) abre una sola sesión. Los pasos de 30 s y de 180 s no se mezclan.
ALTER TABLE member_scan_session ADD CONSTRAINT member_scan_session_code_once UNIQUE (member_id, method, code_step);
