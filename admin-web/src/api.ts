/** Cliente mínimo hacia el BFF. El token CSRF y el manejo de 401 se agregan en SCRUM-60. */
export async function fetchBffHealth(): Promise<{ status: string }> {
  const res = await fetch("/bff/health", { credentials: "same-origin" });
  if (!res.ok) throw new Error(`BFF respondió ${res.status}`);
  return (await res.json()) as { status: string };
}
