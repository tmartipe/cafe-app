/**
 * Tipos de la API admin (`/api/admin/v1`), generados desde `api/openapi-admin.yaml` en cada
 * `npm install` (script `gen:api`). Nunca se editan a mano: si cambia el contrato, se regeneran.
 */
import type { components } from "./generated/admin-api.js";

type Schemas = components["schemas"];

export type StaffLoginRequest = Schemas["StaffLoginRequest"];
export type StaffSession = Schemas["StaffSession"];
export type ChangePasswordRequest = Schemas["ChangePasswordRequest"];
export type StaffUser = StaffSession["user"];
export type TokenPair = StaffSession["tokens"];
