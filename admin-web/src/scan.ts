const CASHIER_CODE_DIGITS = 8;

/**
 * Lo que tipea un lector USB (el contenido del QR) o el staff (el código de caja de 8 dígitos que muestra la app,
 * PTS-R5). El número de socio no identifica en caja (PTS-R5c), así que no es una entrada válida.
 */
export function parseScanInput(raw: string): { code: string } | null {
  const value = raw.trim();
  if (value.toUpperCase().startsWith("CAFE1:")) return { code: value };
  const digits = value.replace(/[\s-]/g, "");
  if (new RegExp(`^\\d{${CASHIER_CODE_DIGITS}}$`).test(digits)) return { code: digits };
  return null;
}

/**
 * Mientras el staff tipea un código de caja, lo deja en grupos de 4 ("4829 1307") y corta en 8 dígitos. Si el texto
 * no es numérico (el lector USB tipeando un QR), lo deja igual.
 */
export function formatScanInput(value: string): string {
  if (!/^[\d\s-]*$/.test(value)) return value;
  const digits = value.replace(/\D/g, "").slice(0, CASHIER_CODE_DIGITS);
  return digits.length > 4 ? `${digits.slice(0, 4)} ${digits.slice(4)}` : digits;
}

/** Ya están los 8 dígitos del código de caja: se puede enviar sin esperar el Enter. */
export function isCompleteCashierCode(value: string): boolean {
  return value.replace(/\D/g, "").length === CASHIER_CODE_DIGITS && /^[\d\s-]*$/.test(value);
}
