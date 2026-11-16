# Constitution

Principios que aplican a todas las features. Si un spec de feature contradice este documento, gana este documento, salvo que se registre una excepción explícita en el `design.md` correspondiente.

## 1. Stack

| Capa | Tecnología |
|---|---|
| Backend | Java 21, Spring Boot 4.1.x (Spring Framework 7), Spring Security 7 (resource server JWT), Spring Data JPA + Hibernate 7, Jackson 3. Spring Modulith 2.1.x **solo** para el registro de eventos de dominio. ArchUnit para verificar las capas |
| Base de datos | PostgreSQL 16, migraciones con Flyway |
| Mobile | Kotlin Multiplatform + Compose Multiplatform 1.12 (Android e iOS); Kotlin 2.4, Android Gradle Plugin 9.3, Gradle 9.5 |
| Mobile: librerías | Ktor Client, kotlinx.serialization, Koin, Room KMP (se agrega con la primera feature que persiste datos), Navigation Compose, kotlinx-datetime |
| Admin panel | React + TypeScript |
| BFF admin | Node.js (TypeScript), sesión en cookie httpOnly; habla con `/api/admin/v1` |
| Push | Firebase Cloud Messaging (APNs para iOS por debajo) |
| Archivos | Almacenamiento de objetos compatible con S3 (imágenes de eventos, torneos y avatares) |
| Contratos | OpenAPI 3.1: fuente de verdad de la API |
| CI | GitHub Actions (backend, mobile, BFF, admin web y lint del contrato OpenAPI) |
| Entorno local | Docker Compose: PostgreSQL, SeaweedFS (S3) y Mailpit (`docker-compose.yml`). Tests de integración con Testcontainers. |

## 2. Principios

### P1. Contract-first
El contrato OpenAPI se escribe y revisa antes que el código. El cliente Ktor, los tipos TypeScript del BFF (desde `openapi-admin.yaml`) y los del admin web (desde `openapi-bff.yaml`) se generan a partir del contrato o se validan contra él en CI.

### P2. El valor se registra en ledgers inmutables
Puntos y créditos **nunca** se guardan como un número que se pisa. Cada movimiento es una fila append-only en un ledger. El saldo es la suma del ledger, cacheada en una tabla de balance que se actualiza en la misma transacción. Las correcciones se hacen con movimientos compensatorios, nunca con `UPDATE` ni `DELETE`.

### P3. Idempotencia en operaciones con valor
Toda operación que crea movimientos de puntos, créditos o canjes de cupones exige el header `Idempotency-Key`. Repetir la misma clave devuelve el resultado original sin duplicar.

### P4. Dinero en unidades mínimas
Los montos se guardan como `BIGINT` en centavos (`amount_minor`) junto con su moneda (`ARS`). Nunca se usan `float` ni `double` para dinero.

### P5. Tiempo en UTC
Las fechas se persisten en UTC (`timestamptz`). La zona de negocio es `America/Argentina/Buenos_Aires` y se usa para reglas como "cumpleaños", "fin del día" o "vence a fin de mes". La conversión a hora local se hace en el cliente.

### P6. La API mobile está versionada y es retrocompatible
Siempre habrá usuarios con versiones viejas de la app. Dentro de `/api/mobile/v1` solo se permiten cambios aditivos. Los cambios incompatibles van a `/v2`, y `/v1` se mantiene hasta que la versión mínima forzada lo permita.

### P7. Privacidad por defecto
Se cumple la Ley 25.326 de Protección de Datos Personales (Argentina) y los requisitos de las tiendas. Se recolecta solo lo necesario, el usuario puede eliminar su cuenta desde la app (requisito de App Store) y las notificaciones de marketing son opt-in.

### P8. Separación de clientes
Los endpoints mobile (`/api/mobile/v1`) y admin (`/api/admin/v1`) tienen controladores y DTOs separados, aunque compartan servicios de dominio. Un rol de usuario final nunca puede llegar a un endpoint admin.

### P9. Todo es auditable
Toda acción del staff que mueve valor o cambia el estado de otro usuario guarda quién la hizo (`actor_id`), cuándo y desde dónde (sucursal o dispositivo).

### P10. Testeable desde el spec
Cada criterio de aceptación tiene al menos un test que lo referencia por ID, por ejemplo `@DisplayName("PTS-R3: ...")`. Una tarea no está terminada si sus requisitos no tienen test.

## 3. Convenciones de código

- **Backend**: paquetes **por capas** bajo `mana.backend`: `controller`, `service`, `repository`, `model`, `dto`, `config`, `exception`, `security` y `common` (detalle en `backend/README.md`). Las dependencias van `controller → service → repository`, nunca al revés, y un controller no usa repositories; `ArchitectureTest` (ArchUnit) lo verifica en cada build. Si una capa crece, se agrupa por dominio dentro de ella (`service/loyalty/`).
- **Dominios y eventos**: los dominios funcionales de `architecture.md` §6 (identity, loyalty, credits…) son agrupaciones lógicas, no paquetes. Un service de un dominio no usa repositories de otro: llama a su service. Las reacciones que no deben bloquear la operación (notificaciones, cupones automáticos) se hacen con eventos de dominio (`ApplicationEventPublisher` + listener transaccional), con el registro de publicaciones de Spring Modulith para no perder eventos.
- **Mobile**: arquitectura por capas en `shared/` (`domain`, `data`, `presentation`, `ui`) y entradas por plataforma en `androidApp/` e `iosApp/`. Usa ViewModel + `StateFlow` con estado inmutable de pantalla. El código específico de plataforma va en `expect/actual`, en el mínimo posible.
- **Spring Boot 4**: usar Jackson 3 (paquetes `tools.jackson.*`), no el módulo deprecado de compatibilidad con Jackson 2. Los tests web usan `MockMvc` o `RestTestClient`.
- **Errores**: siempre RFC 9457 (Problem Details), con un `code` estable legible por máquina (ej. `POINTS_INSUFFICIENT`).
- **IDs públicos**: UUIDv7 en la API. Los IDs internos autoincrementales nunca se exponen.
- **Idioma**: código en inglés, UI en español (es-AR) con strings externalizados desde el día uno.

## 4. Definición de terminado

Una tarea está terminada cuando:
1. Implementa los requisitos referenciados y sus tests pasan.
2. El contrato OpenAPI está actualizado si cambió la API.
3. Las migraciones de Flyway son reversibles o tienen un plan de rollback documentado.
4. La UI funciona en Android **y** iOS cuando corresponde.
5. No hay secretos en el repo.
