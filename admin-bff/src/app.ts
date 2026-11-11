import Fastify, { type FastifyInstance } from "fastify";
import httpProxy from "@fastify/http-proxy";
import type { Config } from "./config.js";

/**
 * Arma la app de Fastify. Separado de server.ts para poder testearla con `inject` sin abrir puertos.
 *
 * Rutas:
 * - GET /bff/health   → estado del BFF
 * - /bff/api/*        → proxy a /api/admin/v1/* (la sesión y el JWT del staff se agregan en SCRUM-59)
 */
export async function buildApp(config: Config): Promise<FastifyInstance> {
  const app = Fastify({
    logger: {
      level: config.logLevel,
      // Nunca loguear credenciales ni cookies (AUTH-NF3).
      redact: ["req.headers.authorization", "req.headers.cookie", 'res.headers["set-cookie"]'],
    },
  });

  app.get("/bff/health", async () => ({ status: "UP" }));

  await app.register(httpProxy, {
    upstream: config.backendUrl,
    prefix: "/bff/api",
    rewritePrefix: "/api/admin/v1",
  });

  return app;
}
