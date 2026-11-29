import { z } from "zod";

/** Valor por defecto de BFF_API_KEY: el mismo que trae el perfil `local` del backend. SOLO DESARROLLO. */
export const DEV_BFF_API_KEY = "dev-only-bff-key";

const LOOPBACK = new Set(["127.0.0.1", "localhost", "::1"]);

/** Variables de entorno del BFF, validadas al arrancar: si falta algo, no levanta. */
const ConfigSchema = z.object({
  HOST: z.string().default("127.0.0.1"),
  PORT: z.coerce.number().int().min(1).max(65535).default(3001),
  BACKEND_URL: z.url().default("http://localhost:8080"),
  LOG_LEVEL: z.enum(["fatal", "error", "warn", "info", "debug", "trace"]).default("info"),
  /** Secreto compartido con el backend (AUTH-R26). */
  BFF_API_KEY: z.string().min(1).default(DEV_BFF_API_KEY),
  /** Cookie `Secure`. Por defecto sí, salvo que el BFF escuche solo en localhost (desarrollo). */
  COOKIE_SECURE: z.enum(["true", "false"]).optional(),
  /** Si el BFF está detrás de un balanceador, para tomar la IP real del navegador (AUTH-R27). */
  TRUST_PROXY: z.enum(["true", "false"]).default("false"),
});

export type Config = {
  host: string;
  port: number;
  backendUrl: string;
  logLevel: string;
  bffApiKey: string;
  cookieSecure: boolean;
  trustProxy: boolean;
};

export function loadConfig(env: NodeJS.ProcessEnv = process.env): Config {
  const parsed = ConfigSchema.safeParse(env);
  if (!parsed.success) {
    throw new Error(`Configuración inválida del BFF:\n${z.prettifyError(parsed.error)}`);
  }
  const c = parsed.data;
  return {
    host: c.HOST,
    port: c.PORT,
    backendUrl: c.BACKEND_URL.replace(/\/+$/, ""),
    logLevel: c.LOG_LEVEL,
    bffApiKey: c.BFF_API_KEY,
    cookieSecure: c.COOKIE_SECURE === undefined ? !LOOPBACK.has(c.HOST) : c.COOKIE_SECURE === "true",
    trustProxy: c.TRUST_PROXY === "true",
  };
}
