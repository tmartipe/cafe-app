# Specs — App de la Cafetería

Especificaciones en formato **Spec Driven Development (SDD)**. Cada feature pasa por tres fases y cada fase se revisa antes de pasar a la siguiente:

1. **`requirements.md`**: qué debe hacer el sistema. Historias de usuario y criterios de aceptación en formato EARS.
2. **`design.md`**: cómo se construye. Modelo de datos, contratos de API, flujos y decisiones técnicas.
3. **`tasks.md`**: plan de implementación. Tareas pequeñas y verificables, trazadas a los requisitos.

Los documentos transversales mandan sobre los de cada feature:

| Archivo | Contenido |
|---|---|
| [`constitution.md`](constitution.md) | Principios no negociables, stack y convenciones |
| [`architecture.md`](architecture.md) | Vista del sistema, módulos, auth, convenciones de API y glosario |

## Features

| # | Feature | Carpeta | Depende de |
|---|---|---|---|
| 01 | Autenticación y perfiles | [`features/01-auth-profiles`](features/01-auth-profiles) | — |
| 02 | Tarjeta de puntos | [`features/02-loyalty-points`](features/02-loyalty-points) | 01 |
| 03 | Créditos de tienda | [`features/03-store-credits`](features/03-store-credits) | 01, 02 (código de socio) |
| 04 | Cupones de descuento | [`features/04-coupons`](features/04-coupons) | 01, 02 (código de socio) |
| 05 | Calendario de eventos | [`features/05-events-calendar`](features/05-events-calendar) | 01 |
| 06 | Torneos | [`features/06-tournaments`](features/06-tournaments) | 01, 05 |
| 07 | Notificaciones | [`features/07-notifications`](features/07-notifications) | 01 (transversal a todas) |

## Orden de implementación sugerido

```
01 Auth/Perfiles ──► 07 Notificaciones (infra base)
        │
        ├──► 02 Puntos ──► 03 Créditos ──► 04 Cupones
        │
        └──► 05 Eventos ──► 06 Torneos
```

La infraestructura de notificaciones (registro de dispositivos y envío) va temprano, porque las demás features publican eventos que disparan pushes.

## Convenciones de los specs

- **IDs de requisito**: `<FEATURE>-R<n>` (ej. `PTS-R3`). Las tareas y los tests referencian estos IDs.
- **Prefijos**: `AUTH`, `PTS`, `CRD`, `CPN`, `EVT`, `TRN`, `NTF`.
- **EARS**: `CUANDO <disparador>, EL sistema DEBERÁ <respuesta>`; `MIENTRAS <estado>…`; `SI <condición no deseada>, ENTONCES…`; `DONDE <feature opcional>…`.
- **Preguntas abiertas**: al final de cada `requirements.md`. Deben resolverse antes de cerrar el diseño.
- Un cambio de comportamiento se hace **primero en el spec**, después en el código.
