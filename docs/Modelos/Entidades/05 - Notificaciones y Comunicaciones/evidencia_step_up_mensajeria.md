---
tags:
  - entidad
  - modulo/05-notificaciones-y-comunicaciones
tabla: evidencia_step_up_mensajeria
clase: EvidenciaStepUpMensajeria
modulo: "05 — Notificaciones y Comunicaciones"
clave_primaria: [id]
columnas: 7
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `evidencia_step_up_mensajeria`

> Módulo [[05_notificaciones|05 — Notificaciones y Comunicaciones]] · clase `EvidenciaStepUpMensajeria`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `jti` | UUID | UQ | no | UQ, la evidencia step-up de un cambio de proveedor se usa una sola vez |
| `operador_id` | UUID | IDX | no | IDX |
| `cambio_id` | UUID | FK IDX | no | FK, IDX |
| `acto` | VARCHAR(10) | — | no | CK: PROPONER|APROBAR |
| `consumida_en` | TIMESTAMPTZ | — | no | — |
| `vence_en` | TIMESTAMPTZ | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `cambio_id` | *sin resolver* | — | no | [[evidencia_step_up_mensajeria.cambio_id → SIN_RESOLVER]] |

## Ver también

- Justificación de negocio: [[05_notificaciones]]
- Diagramas: `docs/entidades/05_notificaciones.puml`
- Índice: [[_Entidades]] · [[Index]]
