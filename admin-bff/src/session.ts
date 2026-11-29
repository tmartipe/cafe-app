import { randomBytes, timingSafeEqual } from "node:crypto";
import type { StaffUser } from "./api-types.js";

/** AUTH-R23: la sesión vence a las 12 h sin uso o a los 7 días del login, lo que pase primero. */
export const IDLE_TIMEOUT_MS = 12 * 60 * 60 * 1000;
export const MAX_LIFETIME_MS = 7 * 24 * 60 * 60 * 1000;

/** Sesión del staff del lado del servidor. Los tokens nunca llegan al navegador. */
export type BffSession = {
  id: string;
  csrfToken: string;
  accessToken: string;
  refreshToken: string;
  /** Epoch ms en que vence el access token. */
  accessExpiresAt: number;
  user: StaffUser;
  createdAt: number;
  lastSeenAt: number;
};

/**
 * Dónde se guardan las sesiones. Hoy en memoria (una sola instancia: si el BFF se reinicia, el staff vuelve a
 * iniciar sesión); el diseño prevé PostgreSQL, que se suma implementando esta misma interfaz.
 */
export interface SessionStore {
  get(id: string): Promise<BffSession | undefined>;
  set(session: BffSession): Promise<void>;
  delete(id: string): Promise<void>;
}

export class MemorySessionStore implements SessionStore {
  private readonly sessions = new Map<string, BffSession>();

  constructor(private readonly now: () => number = Date.now) {}

  async get(id: string): Promise<BffSession | undefined> {
    const session = this.sessions.get(id);
    if (session && isExpired(session, this.now())) {
      this.sessions.delete(id);
      return undefined;
    }
    return session;
  }

  async set(session: BffSession): Promise<void> {
    this.sessions.set(session.id, session);
  }

  async delete(id: string): Promise<void> {
    this.sessions.delete(id);
  }

  /** Borra las vencidas; el servidor lo llama cada tanto para que la memoria no crezca. */
  purgeExpired(): number {
    const now = this.now();
    let purged = 0;
    for (const [id, session] of this.sessions) {
      if (isExpired(session, now)) {
        this.sessions.delete(id);
        purged++;
      }
    }
    return purged;
  }

  get size(): number {
    return this.sessions.size;
  }
}

export function isExpired(session: BffSession, now: number): boolean {
  return now - session.lastSeenAt >= IDLE_TIMEOUT_MS || now - session.createdAt >= MAX_LIFETIME_MS;
}

/** ID de sesión y token CSRF: 32 bytes aleatorios, imposibles de adivinar. */
export function randomToken(): string {
  return randomBytes(32).toString("base64url");
}

/** Comparación en tiempo constante (CSRF). */
export function safeEqual(a: string | undefined, b: string): boolean {
  if (a === undefined) return false;
  const left = Buffer.from(a);
  const right = Buffer.from(b);
  return left.length === right.length && timingSafeEqual(left, right);
}
