import type { FastifyReply } from "fastify";

/** Error RFC 9457 con el mismo formato que la API (common.yaml#/components/schemas/Problem). */
export type FieldError = { field: string; code: string; message: string };

export function sendProblem(
  reply: FastifyReply,
  status: number,
  code: string,
  title: string,
  errors?: FieldError[],
): FastifyReply {
  const body: Record<string, unknown> = { type: "about:blank", title, status, code };
  if (errors && errors.length > 0) body.errors = errors;
  return reply.code(status).type("application/problem+json").send(body);
}

export const Problems = {
  unauthenticated: (reply: FastifyReply) => sendProblem(reply, 401, "AUTH_UNAUTHENTICATED", "Necesitás iniciar sesión"),
  csrfInvalid: (reply: FastifyReply) =>
    sendProblem(reply, 403, "BFF_CSRF_INVALID", "La sesión no es válida. Recargá la página."),
  backendUnavailable: (reply: FastifyReply) =>
    sendProblem(reply, 502, "INTERNAL_ERROR", "No pudimos conectarnos con el servidor. Probá de nuevo en un rato."),
};
