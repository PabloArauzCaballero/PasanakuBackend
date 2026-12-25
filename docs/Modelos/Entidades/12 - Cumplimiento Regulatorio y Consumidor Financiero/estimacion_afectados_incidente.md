---
tags:
  - entidad
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
tabla: estimacion_afectados_incidente
clase: EstimacionAfectadosIncidente
modulo: "12 — Cumplimiento Regulatorio y Consumidor Financiero"
clave_primaria: [id]
columnas: 11
fk_salientes: 3
fk_entrantes: 0
append_only: false
---

# `estimacion_afectados_incidente`

> Módulo [[12_cumplimiento_asfi|12 — Cumplimiento Regulatorio y Consumidor Financiero]] · clase `EstimacionAfectadosIncidente`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `incidente_seguridad_id` | UUID | FK IDX | no | FK, IDX |
| `numero` | INTEGER | — | no | — |
| `anterior` | INTEGER | — | no | — |
| `cantidad` | INTEGER | — | no | — |
| `motivo` | VARCHAR(500) | — | no | — |
| `estado` | VARCHAR(10) | — | no | CK |
| `pedida_por` | UUID | FK | no | FK, M1 |
| `pedida_en` | TIMESTAMPTZ | — | no | — |
| `resuelta_por` | UUID | FK | sí | FK, NULL, M1 |
| `resuelta_en` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_estimacion_afectados_cambio` | CHECK | `anterior`, `cantidad` |
| `ck_estimacion_afectados_motivo` | CHECK | `motivo` |
| `ck_estimacion_afectados_resolucion` | CHECK | `estado`, `resuelta_en`, `resuelta_por` |
| `ck_estimacion_afectados_segunda_persona` | CHECK | `anterior`, `cantidad`, `estado`, `pedida_por`, `resuelta_por` |
| `uq_estimacion_afectados_numero` | UNIQUE | `incidente_seguridad_id`, `numero` |
| `uq_estimacion_afectados_pedida` | UNIQUE parcial | `incidente_seguridad_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `incidente_seguridad_id` | [[incidente_seguridad]] | 12 | no | [[estimacion_afectados_incidente.incidente_seguridad_id → incidente_seguridad]] |
| `pedida_por` | [[usuario]] | ↗ 01 | no | [[estimacion_afectados_incidente.pedida_por → usuario]] |
| `resuelta_por` | [[usuario]] | ↗ 01 | sí | [[estimacion_afectados_incidente.resuelta_por → usuario]] |

## Entidades vecinas

[[incidente_seguridad]] · [[usuario]]

## Ver también

- Justificación de negocio: [[12_cumplimiento_asfi]]
- Diagramas: `docs/entidades/12_cumplimiento_asfi.puml`
- Índice: [[_Entidades]] · [[Index]]
