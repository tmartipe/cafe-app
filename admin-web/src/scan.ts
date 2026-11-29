/** Lo que tipea un lector USB (el contenido del QR) o el staff: un código `CAFE1:…` o un número de socio. */
export function parseScanInput(raw: string): { code: string } | { memberNumber: number } | null {
  const value = raw.trim();
  if (value.toUpperCase().startsWith("CAFE1:")) return { code: value };
  if (/^\d{1,12}$/.test(value)) return { memberNumber: Number(value) };
  return null;
}
