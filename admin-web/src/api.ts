import type { components } from "./generated/bff-api";

/** Tipos del BFF, generados desde `api/openapi-bff.yaml` en cada `npm install` (script `gen:api`). */
export type BffHealth = components["schemas"]["Health"];
export type BffSessionInfo = components["schemas"]["SessionInfo"];

/** Cliente mínimo hacia el BFF. El token CSRF y el manejo de 401 se agregan en SCRUM-60. */
export async function fetchBffHealth(): Promise<BffHealth> {
  const res = await fetch("/bff/health", { credentials: "same-origin" });
  if (!res.ok) throw new Error(`BFF respondió ${res.status}`);
  return (await res.json()) as BffHealth;
}
