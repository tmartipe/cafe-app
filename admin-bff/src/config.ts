import { z } from "zod";

/** Variables de entorno del BFF, validadas al arrancar: si falta algo, no levanta. */
const ConfigSchema = z.object({
  HOST: z.string().default("127.0.0.1"),
  PORT: z.coerce.number().int().min(1).max(65535).default(3001),
  BACKEND_URL: z.url().default("http://localhost:8080"),
  LOG_LEVEL: z.enum(["fatal", "error", "warn", "info", "debug", "trace"]).default("info"),
});

export type Config = {
  host: string;
  port: number;
  backendUrl: string;
  logLevel: string;
};

export function loadConfig(env: NodeJS.ProcessEnv = process.env): Config {
  const parsed = ConfigSchema.safeParse(env);
  if (!parsed.success) {
    throw new Error(`Configuración inválida del BFF:\n${z.prettifyError(parsed.error)}`);
  }
  const c = parsed.data;
  return { host: c.HOST, port: c.PORT, backendUrl: c.BACKEND_URL, logLevel: c.LOG_LEVEL };
}
