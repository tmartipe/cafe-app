import type { ChangePasswordRequest, StaffLoginRequest, StaffSession, StaffUser, TokenPair } from "./api-types.js";

/** Respuesta del backend tal como llegó, para reenviarla sin cambios si es un error (contrato del BFF). */
export type BackendResponse<T> =
  | { ok: true; status: number; body: T }
  | { ok: false; status: number; body: string; contentType: string };

/**
 * Cliente de `/api/admin/v1` para los endpoints propios del BFF (login, refresh, logout). Toda request lleva
 * `X-BFF-Key` y, si se conoce, `X-Forwarded-For` con la IP del navegador (AUTH-R26, R27).
 */
export class BackendClient {
  constructor(
    private readonly baseUrl: string,
    private readonly bffApiKey: string,
  ) {}

  login(body: StaffLoginRequest, clientIp: string): Promise<BackendResponse<StaffSession>> {
    return this.post<StaffSession>("/auth/login", body, clientIp);
  }

  refresh(refreshToken: string, clientIp: string): Promise<BackendResponse<TokenPair>> {
    return this.post<TokenPair>("/auth/refresh", { refreshToken }, clientIp);
  }

  async logout(refreshToken: string, clientIp: string): Promise<void> {
    await this.post<undefined>("/auth/logout", { refreshToken }, clientIp);
  }

  changePassword(body: ChangePasswordRequest, accessToken: string, clientIp: string): Promise<BackendResponse<TokenPair>> {
    return this.post<TokenPair>("/auth/password/change", body, clientIp, accessToken);
  }

  me(accessToken: string, clientIp: string): Promise<BackendResponse<StaffUser>> {
    return this.send<StaffUser>("GET", "/me", undefined, clientIp, accessToken);
  }

  private post<T>(path: string, body: unknown, clientIp: string, accessToken?: string): Promise<BackendResponse<T>> {
    return this.send<T>("POST", path, body, clientIp, accessToken);
  }

  private async send<T>(
    method: string,
    path: string,
    body: unknown,
    clientIp: string,
    accessToken?: string,
  ): Promise<BackendResponse<T>> {
    const headers: Record<string, string> = {
      "X-BFF-Key": this.bffApiKey,
      "X-Forwarded-For": clientIp,
      Accept: "application/json, application/problem+json",
    };
    if (body !== undefined) headers["Content-Type"] = "application/json";
    if (accessToken !== undefined) headers.Authorization = `Bearer ${accessToken}`;

    const init: RequestInit = { method, headers };
    if (body !== undefined) init.body = JSON.stringify(body);
    const response = await fetch(`${this.baseUrl}/api/admin/v1${path}`, init);
    if (response.ok) {
      const text = await response.text();
      return { ok: true, status: response.status, body: (text ? JSON.parse(text) : undefined) as T };
    }
    return {
      ok: false,
      status: response.status,
      body: await response.text(),
      contentType: response.headers.get("content-type") ?? "application/problem+json",
    };
  }
}
