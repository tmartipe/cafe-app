import { afterAll, beforeAll, describe, expect, it } from "vitest";
import type { FastifyInstance } from "fastify";
import { buildApp } from "../src/app.js";
import { loadConfig } from "../src/config.js";

describe("GET /bff/health", () => {
  let app: FastifyInstance;

  beforeAll(async () => {
    app = await buildApp(loadConfig({ LOG_LEVEL: "error" }));
  });

  afterAll(async () => {
    await app.close();
  });

  it("responde UP", async () => {
    const res = await app.inject({ method: "GET", url: "/bff/health" });
    expect(res.statusCode).toBe(200);
    expect(res.json()).toEqual({ status: "UP" });
  });
});

describe("loadConfig", () => {
  it("rechaza una BACKEND_URL inválida", () => {
    expect(() => loadConfig({ BACKEND_URL: "no-es-una-url" })).toThrow(/Configuración inválida/);
  });

  it("usa valores por defecto para desarrollo local", () => {
    expect(loadConfig({})).toMatchObject({ port: 3001, backendUrl: "http://localhost:8080" });
  });
});
