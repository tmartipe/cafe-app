# Contratos de la API

Fuente de verdad de la API (constitution P1, contract-first). El código se adapta al contrato, no al revés. Un cambio de comportamiento va primero al spec (`specs/`), después al contrato y por último al código.

| Archivo | Qué describe | Lo consume | Ticket |
|---|---|---|---|
| [`common.yaml`](common.yaml) | `Problem` (RFC 9457), respuestas de error, `TokenPair`, `StaffUser` y tipos base | Los otros tres | SCRUM-63 |
| [`openapi-mobile.yaml`](openapi-mobile.yaml) | `/api/mobile/v1`: `app-config`, auth y `/me` | App Android/iOS | SCRUM-21 |
| [`openapi-admin.yaml`](openapi-admin.yaml) | `/api/admin/v1`: auth de staff (solo desde el BFF, con `X-BFF-Key`) | BFF | SCRUM-22 |
| [`openapi-bff.yaml`](openapi-bff.yaml) | `/bff/*`: sesión del staff con cookie y CSRF | Admin web | SCRUM-63 |

Convenciones (códigos HTTP, errores, límites de campos, headers): `specs/architecture.md` §5.

## Validar

```powershell
# Verificador propio (refs, operationIds, seguridad y que los ejemplos validen contra su esquema)
pip install pyyaml jsonschema
python scripts/check-openapi.py api

# Lint con Redocly (reglas en redocly.yaml, en la raíz)
npx @redocly/cli lint

# Versión y changelog contra main (lo corre el CI en cada PR, sobre los contratos unidos con bundle)
python scripts/check-contract-versions.py --base build/api/base --head build/api/head --changelog api/CHANGELOG.md
```

## Generar código

Los contratos referencian `common.yaml` con `$ref`. Para generar código primero se unen en un solo archivo:

```powershell
npx @redocly/cli bundle mobile -o build/api/openapi-mobile.bundled.yaml
```

La elección del generador para Kotlin y TypeScript, y el chequeo en CI de que el código generado está al día, se definen en SCRUM-23 y SCRUM-20.

## Versionado

Hay dos niveles de versión, y no hay que confundirlos:

| Nivel | Dónde | Cuándo cambia |
|---|---|---|
| **Versión de ruta** | `/api/mobile/v1`, `/api/admin/v1` | Solo con un cambio **incompatible**. Se crea `/v2` y `/v1` sigue funcionando hasta que la versión mínima forzada de la app lo permita (constitution P6). |
| **Versión del contrato** | `info.version` de cada YAML (semver) | En **cada** cambio del contrato. |

Reglas de `info.version`:
- **MAJOR**: cambio incompatible. Solo junto con una ruta nueva (`/v2`), en un archivo nuevo (`openapi-mobile-v2.yaml`).
- **MINOR**: cambio aditivo: endpoint, campo opcional de request, campo de respuesta o código de error nuevos.
- **PATCH**: solo documentación, descripciones o ejemplos.

**Cada PR que toca un contrato** sube `info.version`, agrega la entrada en [`CHANGELOG.md`](CHANGELOG.md) con su ticket, y pasa el chequeo de cambios incompatibles del CI (SCRUM-20). El código que implementa el cambio va en el mismo PR o en uno posterior, nunca antes (contract-first).

Cuando cambia `common.yaml`, se sube también la versión (MINOR o PATCH) de cada contrato que usa lo modificado.

## Reglas para cambiar un contrato

- Dentro de `v1` solo hay cambios **aditivos**: campos opcionales nuevos, endpoints nuevos, códigos de error nuevos (constitution P6).
- Nunca se renombra ni se borra un campo, ni se vuelve obligatorio uno opcional en un request.
- Todo string declara `maxLength`; todo error de ejemplo usa un `code` existente.
