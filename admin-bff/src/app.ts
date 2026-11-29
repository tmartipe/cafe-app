import Fastify, { type FastifyInstance, type FastifyReply, type FastifyRequest } from "fastify";
import httpProxy from "@fastify/http-proxy";
import { z } from "zod";
import type { Config } from "./config.js";
import { BackendClient } from "./backend.js";
import { clearedSessionCookie, readCookie, SESSION_COOKIE, sessionCookie } from "./cookies.js";
import { Problems, sendProblem } from "./problem.js";
import {
  type BffSession,
  MAX_LIFETIME_MS,
  MemorySessionStore,
  randomToken,
  safeEqual,
  type SessionStore,
} from "./session.js";

declare module "fastify" {
  interface FastifyRequest {
    /** Sesión del staff, si la request trajo una cookie válida. */
    bffSession: BffSession | null;
  }
}

/** Si al access token le queda menos que esto, se renueva antes de reenviar la request (design.md). */
export const REFRESH_MARGIN_MS = 60_000;

export type AppOptions = {
  store?: SessionStore;
  now?: () => number;
};

const LoginBody = z.object({
  email: z.email().max(254),
  password: z.string().min(1).max(128),
});

const ChangePasswordBody = z.object({
  currentPassword: z.string().min(1).max(128),
  newPassword: z.string().min(8).max(128),
});

function validationProblem(reply: FastifyReply, error: z.ZodError) {
  const errors = error.issues.map((issue) => ({
    field: String(issue.path[0] ?? ""),
    code: issue.code === "invalid_type" ? "REQUIRED" : issue.code === "too_small" ? "TOO_SHORT" : "INVALID_FORMAT",
    message: issue.message,
  }));
  return sendProblem(reply, 400, "VALIDATION_FAILED", "Revisá los datos ingresados", errors);
}

/**
 * Arma la app de Fastify. Separado de server.ts para poder testearla con `inject` sin abrir puertos.
 *
 * Rutas (contrato: api/openapi-bff.yaml):
 * - GET  /bff/health
 * - POST /bff/login    → crea la sesión y la cookie (AUTH-R21)
 * - GET  /bff/session  → staff logueado y token CSRF
 * - POST /bff/logout   → revoca el refresh token, destruye la sesión y borra la cookie (AUTH-R24)
 * - POST /bff/password/change → cambia la contraseña y guarda en la sesión los tokens nuevos (AUTH-R22)
 * - /bff/api/*         → proxy a /api/admin/v1/* con el JWT del staff, X-BFF-Key y X-Forwarded-For (AUTH-R26, R27)
 *
 * Todo método distinto de GET con sesión exige el header X-CSRF-Token (AUTH-R23).
 */
export async function buildApp(config: Config, options: AppOptions = {}): Promise<FastifyInstance> {
  const now = options.now ?? Date.now;
  const store = options.store ?? new MemorySessionStore(now);
  const backend = new BackendClient(config.backendUrl, config.bffApiKey);
  const refreshing = new Map<string, Promise<BffSession | null>>();

  const app = Fastify({
    trustProxy: config.trustProxy,
    logger: {
      level: config.logLevel,
      // Nunca loguear credenciales ni cookies (AUTH-NF3).
      redact: ["req.headers.authorization", "req.headers.cookie", "req.headers['x-csrf-token']", 'res.headers["set-cookie"]'],
    },
  });
  app.decorateRequest("bffSession", null);

  if (store instanceof MemorySessionStore) {
    const timer = setInterval(() => store.purgeExpired(), 10 * 60 * 1000);
    timer.unref();
    app.addHook("onClose", async () => clearInterval(timer));
  }

  // Carga la sesión de la cookie y renueva su "último uso" (12 h sin uso, AUTH-R23).
  app.addHook("onRequest", async (request) => {
    const id = readCookie(request.headers.cookie, SESSION_COOKIE);
    if (!id) return;
    const session = await store.get(id);
    if (!session) return;
    session.lastSeenAt = now();
    await store.set(session);
    request.bffSession = session;
  });

  const setCookie = (reply: FastifyReply, session: BffSession) =>
    reply.header(
      "set-cookie",
      sessionCookie(session.id, Math.max(0, Math.floor((session.createdAt + MAX_LIFETIME_MS - now()) / 1000)), config.cookieSecure),
    );
  const clearCookie = (reply: FastifyReply) => reply.header("set-cookie", clearedSessionCookie(config.cookieSecure));

  /** CSRF: el header tiene que coincidir con el token de la sesión. */
  const csrfOk = (request: FastifyRequest, session: BffSession) => {
    const header = request.headers["x-csrf-token"];
    return safeEqual(typeof header === "string" ? header : undefined, session.csrfToken);
  };

  /** Devuelve la sesión con un access token vigente, o null si el refresh falló (la sesión se destruye). */
  const ensureFresh = async (session: BffSession, clientIp: string): Promise<BffSession | null> => {
    if (session.accessExpiresAt - now() > REFRESH_MARGIN_MS) return session;
    const inFlight = refreshing.get(session.id);
    if (inFlight) return inFlight;
    const task = (async () => {
      const result = await backend.refresh(session.refreshToken, clientIp);
      if (!result.ok) {
        await store.delete(session.id);
        return null;
      }
      session.accessToken = result.body.accessToken;
      session.refreshToken = result.body.refreshToken;
      session.accessExpiresAt = now() + result.body.expiresIn * 1000;
      await store.set(session);
      return session;
    })().finally(() => refreshing.delete(session.id));
    refreshing.set(session.id, task);
    return task;
  };

  app.get("/bff/health", async () => ({ status: "UP" }));

  app.post("/bff/login", async (request, reply) => {
    const parsed = LoginBody.safeParse(request.body);
    if (!parsed.success) return validationProblem(reply, parsed.error);
    let result: Awaited<ReturnType<BackendClient["login"]>>;
    try {
      result = await backend.login(parsed.data, request.ip);
    } catch (err) {
      request.log.error({ err }, "No se pudo llamar al backend en el login");
      return Problems.backendUnavailable(reply);
    }
    if (!result.ok) {
      return reply.code(result.status).type(result.contentType).send(result.body);
    }
    // Una sesión anterior en el mismo navegador se descarta: el ID siempre es nuevo (evita session fixation).
    if (request.bffSession) await store.delete(request.bffSession.id);
    const created = now();
    const session: BffSession = {
      id: randomToken(),
      csrfToken: randomToken(),
      accessToken: result.body.tokens.accessToken,
      refreshToken: result.body.tokens.refreshToken,
      accessExpiresAt: created + result.body.tokens.expiresIn * 1000,
      user: result.body.user,
      createdAt: created,
      lastSeenAt: created,
    };
    await store.set(session);
    setCookie(reply, session);
    return { user: session.user, csrfToken: session.csrfToken };
  });

  app.get("/bff/session", async (request, reply) => {
    const session = request.bffSession;
    if (!session) return Problems.unauthenticated(clearCookie(reply));
    return { user: session.user, csrfToken: session.csrfToken };
  });

  app.post("/bff/logout", async (request, reply) => {
    const session = request.bffSession;
    if (!session) {
      clearCookie(reply);
      return reply.code(204).send();
    }
    if (!csrfOk(request, session)) return Problems.csrfInvalid(reply);
    await store.delete(session.id);
    try {
      await backend.logout(session.refreshToken, request.ip);
    } catch (err) {
      // La sesión del BFF ya no existe; el refresh token vence solo (12 h sin uso).
      request.log.warn({ err }, "No se pudo revocar el refresh token en el backend");
    }
    clearCookie(reply);
    return reply.code(204).send();
  });

  app.post("/bff/password/change", async (request, reply) => {
    const session = request.bffSession;
    if (!session) return Problems.unauthenticated(clearCookie(reply));
    if (!csrfOk(request, session)) return Problems.csrfInvalid(reply);
    const parsed = ChangePasswordBody.safeParse(request.body);
    if (!parsed.success) return validationProblem(reply, parsed.error);

    let result: Awaited<ReturnType<BackendClient["changePassword"]>>;
    try {
      const fresh = await ensureFresh(session, request.ip);
      if (!fresh) return Problems.unauthenticated(clearCookie(reply));
      result = await backend.changePassword(parsed.data, fresh.accessToken, request.ip);
    } catch (err) {
      request.log.error({ err }, "No se pudo cambiar la contraseña en el backend");
      return Problems.backendUnavailable(reply);
    }
    if (!result.ok) {
      return reply.code(result.status).type(result.contentType).send(result.body);
    }
    // El backend rotó la sesión: los tokens viejos ya no sirven y los nuevos no tienen la restricción.
    session.accessToken = result.body.accessToken;
    session.refreshToken = result.body.refreshToken;
    session.accessExpiresAt = now() + result.body.expiresIn * 1000;
    session.user = { ...session.user, mustChangePassword: false };
    await store.set(session);
    return { user: session.user };
  });

  await app.register(httpProxy, {
    upstream: config.backendUrl,
    prefix: "/bff/api",
    rewritePrefix: "/api/admin/v1",
    preHandler: async (request, reply) => {
      const session = request.bffSession;
      if (!session) return Problems.unauthenticated(clearCookie(reply));
      if (request.method !== "GET" && request.method !== "HEAD" && !csrfOk(request, session)) {
        return Problems.csrfInvalid(reply);
      }
      let fresh: BffSession | null;
      try {
        fresh = await ensureFresh(session, request.ip);
      } catch (err) {
        request.log.error({ err }, "No se pudo renovar el access token");
        return Problems.backendUnavailable(reply);
      }
      if (!fresh) return Problems.unauthenticated(clearCookie(reply));
      request.bffSession = fresh;
      return undefined;
    },
    replyOptions: {
      rewriteRequestHeaders: (request, headers) => {
        const forwarded = { ...headers };
        delete forwarded.cookie;
        delete forwarded["x-csrf-token"];
        delete forwarded["x-forwarded-for"];
        const session = (request as FastifyRequest).bffSession;
        if (session) forwarded.authorization = `Bearer ${session.accessToken}`;
        forwarded["x-bff-key"] = config.bffApiKey;
        forwarded["x-forwarded-for"] = (request as FastifyRequest).ip;
        return forwarded;
      },
    },
  });

  return app;
}
