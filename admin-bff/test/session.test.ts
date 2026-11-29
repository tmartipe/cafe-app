import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from "vitest";
import Fastify, { type FastifyInstance } from "fastify";
import { buildApp } from "../src/app.js";
import { loadConfig } from "../src/config.js";
import { IDLE_TIMEOUT_MS, MemorySessionStore } from "../src/session.js";

const BFF_KEY = "test-bff-key";
const user = {
  id: "0193a6d2-7c4e-7b1a-9f00-3c2d1e0f4a5b",
  email: "admin@mana.local",
  firstName: "Administrador",
  role: "ADMIN",
  mustChangePassword: true,
};

type Call = { url: string; headers: Record<string, unknown>; body: unknown };

/** Backend falso: graba lo que recibe y responde como /api/admin/v1. */
async function fakeBackend() {
  const calls: Call[] = [];
  let refreshOk = true;
  let tokenCounter = 1;
  const backend = Fastify();
  backend.addHook("onRequest", async (request) => {
    calls.push({ url: request.url, headers: { ...request.headers }, body: undefined });
  });
  backend.addHook("preHandler", async (request) => {
    const last = calls[calls.length - 1];
    if (last) last.body = request.body;
  });
  backend.post("/api/admin/v1/auth/login", async (request, reply) => {
    const body = request.body as { email: string; password: string };
    if (body.password !== "la-correcta") {
      return reply
        .code(401)
        .type("application/problem+json")
        .send({ type: "about:blank", title: "Email o contraseña incorrectos", status: 401, code: "AUTH_INVALID_CREDENTIALS" });
    }
    return {
      tokens: { accessToken: "access-1", refreshToken: "rt-1", tokenType: "Bearer", expiresIn: 900 },
      user,
    };
  });
  backend.post("/api/admin/v1/auth/refresh", async (_request, reply) => {
    if (!refreshOk) {
      return reply.code(401).type("application/problem+json").send({ status: 401, code: "AUTH_REFRESH_INVALID" });
    }
    tokenCounter++;
    return { accessToken: `access-${tokenCounter}`, refreshToken: `rt-${tokenCounter}`, tokenType: "Bearer", expiresIn: 900 };
  });
  backend.post("/api/admin/v1/auth/logout", async (_request, reply) => reply.code(204).send());
  backend.post("/api/admin/v1/auth/password/change", async (request, reply) => {
    const body = request.body as { currentPassword: string };
    if (body.currentPassword !== "la-correcta") {
      return reply
        .code(422)
        .type("application/problem+json")
        .send({ type: "about:blank", title: "La contraseña actual no es correcta", status: 422, code: "AUTH_CURRENT_PASSWORD_INVALID" });
    }
    return { accessToken: "access-changed", refreshToken: "rt-changed", tokenType: "Bearer", expiresIn: 900 };
  });
  backend.all("/api/admin/v1/echo", async (request) => ({ method: request.method, authorization: request.headers.authorization }));
  await backend.listen({ host: "127.0.0.1", port: 0 });
  const address = backend.server.address();
  const port = typeof address === "object" && address ? address.port : 0;
  return {
    backend,
    url: `http://127.0.0.1:${port}`,
    calls,
    failRefresh: () => {
      refreshOk = false;
    },
    reset: () => {
      calls.length = 0;
      refreshOk = true;
      tokenCounter = 1;
    },
  };
}

describe("sesión del staff en el BFF", () => {
  let fake: Awaited<ReturnType<typeof fakeBackend>>;
  let app: FastifyInstance;
  let clock: number;
  let store: MemorySessionStore;

  beforeAll(async () => {
    fake = await fakeBackend();
  });

  afterAll(async () => {
    await fake.backend.close();
  });

  beforeEach(async () => {
    fake.reset();
    clock = Date.parse("2026-11-29T12:00:00Z");
    store = new MemorySessionStore(() => clock);
    app = await buildApp(
      loadConfig({ LOG_LEVEL: "error", BACKEND_URL: fake.url, BFF_API_KEY: BFF_KEY, COOKIE_SECURE: "true" }),
      { store, now: () => clock },
    );
  });

  afterEach(async () => {
    await app.close();
  });

  async function login(password = "la-correcta") {
    const res = await app.inject({
      method: "POST",
      url: "/bff/login",
      payload: { email: "admin@mana.local", password },
      remoteAddress: "190.0.2.10",
    });
    const setCookie = res.headers["set-cookie"];
    const cookie = typeof setCookie === "string" ? setCookie.split(";")[0] : undefined;
    return { res, cookie, csrf: res.statusCode === 200 ? (res.json() as { csrfToken: string }).csrfToken : undefined };
  }

  it("AUTH-R21: el login crea la sesión y al navegador solo le llega una cookie httpOnly", async () => {
    const { res } = await login();

    expect(res.statusCode).toBe(200);
    const body = res.json() as { user: unknown; csrfToken: string };
    expect(body.user).toEqual(user);
    expect(body.csrfToken.length).toBeGreaterThanOrEqual(16);
    expect(res.body).not.toContain("access-1");
    expect(res.body).not.toContain("rt-1");
    const cookie = String(res.headers["set-cookie"]);
    expect(cookie).toMatch(/^mana_admin_sid=[A-Za-z0-9_-]{43};/);
    expect(cookie).toContain("HttpOnly");
    expect(cookie).toContain("SameSite=Lax");
    expect(cookie).toContain("Secure");

    const call = fake.calls.find((c) => c.url === "/api/admin/v1/auth/login");
    expect(call?.headers["x-bff-key"]).toBe(BFF_KEY);
    expect(call?.headers["x-forwarded-for"]).toBe("190.0.2.10");
  });

  it("reenvía sin cambios el error del backend y valida el body", async () => {
    const wrong = await login("otra");
    const invalid = await app.inject({ method: "POST", url: "/bff/login", payload: { email: "no-es-email" } });

    expect(wrong.res.statusCode).toBe(401);
    expect(wrong.res.json()).toMatchObject({ code: "AUTH_INVALID_CREDENTIALS" });
    expect(wrong.res.headers["set-cookie"]).toBeUndefined();
    expect(invalid.statusCode).toBe(400);
    expect(invalid.json()).toMatchObject({ code: "VALIDATION_FAILED" });
  });

  it("GET /bff/session devuelve el staff y el CSRF; sin cookie, 401", async () => {
    const { cookie, csrf } = await login();

    const withCookie = await app.inject({ method: "GET", url: "/bff/session", headers: { cookie: cookie ?? "" } });
    const without = await app.inject({ method: "GET", url: "/bff/session" });

    expect(withCookie.statusCode).toBe(200);
    expect(withCookie.json()).toEqual({ user, csrfToken: csrf });
    expect(without.statusCode).toBe(401);
  });

  it("AUTH-R24: el logout exige CSRF, revoca el refresh token y borra la cookie", async () => {
    const { cookie, csrf } = await login();

    const noCsrf = await app.inject({ method: "POST", url: "/bff/logout", headers: { cookie: cookie ?? "" } });
    expect(noCsrf.statusCode).toBe(403);
    expect(noCsrf.json()).toMatchObject({ code: "BFF_CSRF_INVALID" });

    const res = await app.inject({ method: "POST", url: "/bff/logout", headers: { cookie: cookie ?? "", "x-csrf-token": csrf ?? "" } });

    expect(res.statusCode).toBe(204);
    expect(String(res.headers["set-cookie"])).toContain("Max-Age=0");
    expect(fake.calls.find((c) => c.url === "/api/admin/v1/auth/logout")?.body).toEqual({ refreshToken: "rt-1" });
    expect(store.size).toBe(0);
    expect((await app.inject({ method: "GET", url: "/bff/session", headers: { cookie: cookie ?? "" } })).statusCode).toBe(401);
  });

  it("el proxy agrega el JWT, X-BFF-Key y X-Forwarded-For, y no reenvía la cookie", async () => {
    const { cookie, csrf } = await login();

    const get = await app.inject({ method: "GET", url: "/bff/api/echo", headers: { cookie: cookie ?? "" }, remoteAddress: "190.0.2.20" });
    const postNoCsrf = await app.inject({ method: "POST", url: "/bff/api/echo", headers: { cookie: cookie ?? "" } });
    const post = await app.inject({ method: "POST", url: "/bff/api/echo", headers: { cookie: cookie ?? "", "x-csrf-token": csrf ?? "" } });
    const anonymous = await app.inject({ method: "GET", url: "/bff/api/echo" });

    expect(get.statusCode).toBe(200);
    expect(get.json()).toEqual({ method: "GET", authorization: "Bearer access-1" });
    const forwarded = fake.calls.find((c) => c.url === "/api/admin/v1/echo");
    expect(forwarded?.headers["x-bff-key"]).toBe(BFF_KEY);
    expect(forwarded?.headers["x-forwarded-for"]).toBe("190.0.2.20");
    expect(forwarded?.headers.cookie).toBeUndefined();
    expect(postNoCsrf.statusCode).toBe(403);
    expect(post.statusCode).toBe(200);
    expect(anonymous.statusCode).toBe(401);
  });

  it("renueva el access token cuando le falta menos de un minuto, una sola vez aunque lleguen requests juntas", async () => {
    const { cookie } = await login();
    clock += 14.5 * 60 * 1000; // el access token dura 15 min

    const [a, b] = await Promise.all([
      app.inject({ method: "GET", url: "/bff/api/echo", headers: { cookie: cookie ?? "" } }),
      app.inject({ method: "GET", url: "/bff/api/echo", headers: { cookie: cookie ?? "" } }),
    ]);

    expect(a.json()).toEqual({ method: "GET", authorization: "Bearer access-2" });
    expect(b.json()).toEqual({ method: "GET", authorization: "Bearer access-2" });
    expect(fake.calls.filter((c) => c.url === "/api/admin/v1/auth/refresh")).toHaveLength(1);
  });

  it("si el refresh falla, destruye la sesión y responde 401", async () => {
    const { cookie } = await login();
    fake.failRefresh();
    clock += 15 * 60 * 1000;

    const res = await app.inject({ method: "GET", url: "/bff/api/echo", headers: { cookie: cookie ?? "" } });

    expect(res.statusCode).toBe(401);
    expect(store.size).toBe(0);
  });

  it("AUTH-R23: a las 12 h sin uso la sesión vence", async () => {
    const { cookie } = await login();
    clock += IDLE_TIMEOUT_MS;

    const res = await app.inject({ method: "GET", url: "/bff/session", headers: { cookie: cookie ?? "" } });

    expect(res.statusCode).toBe(401);
  });

  it("AUTH-R22: el cambio de contraseña guarda los tokens nuevos y saca la restricción", async () => {
    const { cookie, csrf } = await login();
    const headers = { cookie: cookie ?? "", "x-csrf-token": csrf ?? "" };

    const noCsrf = await app.inject({
      method: "POST",
      url: "/bff/password/change",
      headers: { cookie: cookie ?? "" },
      payload: { currentPassword: "la-correcta", newPassword: "una-contraseña-nueva" },
    });
    const wrong = await app.inject({
      method: "POST",
      url: "/bff/password/change",
      headers,
      payload: { currentPassword: "otra", newPassword: "una-contraseña-nueva" },
    });
    const ok = await app.inject({
      method: "POST",
      url: "/bff/password/change",
      headers,
      payload: { currentPassword: "la-correcta", newPassword: "una-contraseña-nueva" },
    });

    expect(noCsrf.statusCode).toBe(403);
    expect(wrong.statusCode).toBe(422);
    expect(wrong.json()).toMatchObject({ code: "AUTH_CURRENT_PASSWORD_INVALID" });
    expect(ok.statusCode).toBe(200);
    expect(ok.json()).toEqual({ user: { ...user, mustChangePassword: false } });
    const change = fake.calls.filter((c) => c.url === "/api/admin/v1/auth/password/change").pop();
    expect(change?.headers.authorization).toBe("Bearer access-1");
    const echo = await app.inject({ method: "GET", url: "/bff/api/echo", headers: { cookie: cookie ?? "" } });
    expect(echo.json()).toEqual({ method: "GET", authorization: "Bearer access-changed" });
    const session = await app.inject({ method: "GET", url: "/bff/session", headers: { cookie: cookie ?? "" } });
    expect(session.json()).toMatchObject({ user: { mustChangePassword: false } });
  });

  it("valida la contraseña nueva antes de llamar al backend", async () => {
    const { cookie, csrf } = await login();

    const res = await app.inject({
      method: "POST",
      url: "/bff/password/change",
      headers: { cookie: cookie ?? "", "x-csrf-token": csrf ?? "" },
      payload: { currentPassword: "la-correcta", newPassword: "corta" },
    });

    expect(res.statusCode).toBe(400);
    expect(res.json()).toMatchObject({ code: "VALIDATION_FAILED", errors: [{ field: "newPassword", code: "TOO_SHORT" }] });
  });
});
