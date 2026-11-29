/** Cookie de sesión del admin (AUTH-R21). Solo lleva el ID; nada más viaja al navegador. */
export const SESSION_COOKIE = "mana_admin_sid";

/** Lee una cookie del header `Cookie`. */
export function readCookie(header: string | undefined, name: string): string | undefined {
  if (!header) return undefined;
  for (const part of header.split(";")) {
    const index = part.indexOf("=");
    if (index === -1) continue;
    if (part.slice(0, index).trim() === name) {
      const value = part.slice(index + 1).trim();
      try {
        return decodeURIComponent(value);
      } catch {
        return undefined;
      }
    }
  }
  return undefined;
}

/** `Set-Cookie` de la sesión: httpOnly, SameSite=Lax y `Secure` salvo en desarrollo local. */
export function sessionCookie(id: string, maxAgeSeconds: number, secure: boolean): string {
  const parts = [`${SESSION_COOKIE}=${encodeURIComponent(id)}`, "Path=/", "HttpOnly", "SameSite=Lax", `Max-Age=${maxAgeSeconds}`];
  if (secure) parts.push("Secure");
  return parts.join("; ");
}

/** `Set-Cookie` que borra la sesión del navegador. */
export function clearedSessionCookie(secure: boolean): string {
  return sessionCookie("", 0, secure);
}
