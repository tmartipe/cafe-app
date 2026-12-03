import type { components } from "./generated/bff-api";
import type { components as AdminComponents } from "./generated/admin-api";

/** Tipos del BFF, generados desde `api/openapi-bff.yaml` en cada `npm install` (script `gen:api`). */
export type BffHealth = components["schemas"]["Health"];
export type BffSessionInfo = components["schemas"]["SessionInfo"];
export type StaffUser = BffSessionInfo["user"];

/** Error del BFF en formato RFC 9457 (o un error de red, con `status` 0). */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
    /** Segundos del header `Retry-After` en un 429. */
    readonly retryAfterSeconds?: number,
  ) {
    super(message);
    this.name = "ApiError";
  }
}

async function toApiError(res: Response): Promise<ApiError> {
  try {
    const body = (await res.json()) as { code?: string; title?: string };
    const retryAfter = Number(res.headers.get("Retry-After"));
    return new ApiError(
      res.status,
      body.code ?? "UNKNOWN",
      body.title ?? `El BFF respondió ${res.status}`,
      Number.isFinite(retryAfter) && retryAfter > 0 ? retryAfter : undefined,
    );
  } catch {
    return new ApiError(res.status, "UNKNOWN", `El BFF respondió ${res.status}`);
  }
}

async function request(path: string, init: RequestInit = {}): Promise<Response> {
  try {
    return await fetch(path, { credentials: "same-origin", ...init });
  } catch {
    throw new ApiError(0, "NETWORK", "Sin conexión con el BFF");
  }
}

export async function fetchBffHealth(): Promise<BffHealth> {
  const res = await request("/bff/health");
  if (!res.ok) throw await toApiError(res);
  return (await res.json()) as BffHealth;
}

/** Sesión actual, o `null` si no hay (401). */
export async function fetchSession(): Promise<BffSessionInfo | null> {
  const res = await request("/bff/session");
  if (res.status === 401) return null;
  if (!res.ok) throw await toApiError(res);
  return (await res.json()) as BffSessionInfo;
}

/** AUTH-R21: el BFF crea la sesión y deja la cookie; acá solo llegan el staff y el token CSRF. */
export async function login(email: string, password: string): Promise<BffSessionInfo> {
  const res = await request("/bff/login", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ email, password }),
  });
  if (!res.ok) throw await toApiError(res);
  return (await res.json()) as BffSessionInfo;
}

/** AUTH-R24. Si la sesión ya no existía, también termina bien. */
export async function logout(csrfToken: string): Promise<void> {
  const res = await request("/bff/logout", { method: "POST", headers: { "X-CSRF-Token": csrfToken } });
  if (!res.ok && res.status !== 401) throw await toApiError(res);
}

/** AUTH-R22: el BFF guarda los tokens nuevos; acá vuelve el staff ya sin "debe cambiar la contraseña". */
export async function changePassword(csrfToken: string, currentPassword: string, newPassword: string): Promise<StaffUser> {
  const res = await request("/bff/password/change", {
    method: "POST",
    headers: { "Content-Type": "application/json", "X-CSRF-Token": csrfToken },
    body: JSON.stringify({ currentPassword, newPassword }),
  });
  if (!res.ok) throw await toApiError(res);
  return ((await res.json()) as { user: StaffUser }).user;
}

/** Tipos de la API admin que el BFF reenvía en `/bff/api/*`, generados desde `api/openapi-admin.yaml`. */
export type ScanSession = AdminComponents["schemas"]["ScanSession"];

/** Request a `/bff/api/*` (proxy a `/api/admin/v1/*`) con el token CSRF en todo método distinto de GET. */
async function adminApi<T>(path: string, csrfToken: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers);
  if (init.method && init.method !== "GET") headers.set("X-CSRF-Token", csrfToken);
  if (init.body) headers.set("Content-Type", "application/json");
  const res = await request(`/bff/api${path}`, { ...init, headers });
  if (!res.ok) throw await toApiError(res);
  return (await res.json()) as T;
}

/** PTS-R3–R5: identificar al socio con el código del QR (o lo que tipeó el lector USB) o con el código de caja. */
export function openScanSession(csrfToken: string, input: { code: string }): Promise<ScanSession> {
  return adminApi<ScanSession>("/scan-sessions", csrfToken, { method: "POST", body: JSON.stringify(input) });
}
