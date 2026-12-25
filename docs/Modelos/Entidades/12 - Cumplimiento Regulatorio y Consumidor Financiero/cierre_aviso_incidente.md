---
tags:
  - entidad
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
tabla: cierre_aviso_incidente
clase: CierreAvisoIncidente
modulo: "12 — Cumplimiento Regulatorio y Consumidor Financiero"
clave_primaria: [id]
columnas: 12
fk_salientes: 3
fk_entrantes: 0
append_only: false
---

# `cierre_aviso_incidente`

> Módulo [[12_cumplimiento_asfi|12 — Cumplimiento Regulatorio y Consumidor Financiero]] · clase `CierreAvisoIncidente`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `incidente_seguridad_id` | UUID | FK IDX | no | FK, IDX |
| `estado` | VARCHAR(10) | — | no | CK |
| `declarados` | INTEGER | — | no | — |
| `afectados` | INTEGER | — | no | — |
| `avisados` | INTEGER | — | no | — |
| `sin_avisar` | INTEGER | — | no | — |
| `motivo` | VARCHAR(500) | — | no | — |
| `pedido_por` | UUID | FK | no | FK, M1 |
| `pedido_en` | TIMESTAMPTZ | — | no | — |
| `resuelto_por` | UUID | FK | sí | FK, NULL, M1 |
| `resuelto_en` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_cierre_aviso_motivo` | CHECK | `motivo` |
| `ck_cierre_aviso_resolucion` | CHECK | `estado`, `resuelto_en`, `resuelto_por` |
| `ck_cierre_aviso_segunda_persona` | CHECK | `estado`, `pedido_por`, `resuelto_por` |
| `uq_cierre_aviso_pedido` | UNIQUE parcial | `incidente_seguridad_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `incidente_seguridad_id` | [[incidente_seguridad]] | 12 | no | [[cierre_aviso_incidente.incidente_seguridad_id → incidente_seguridad]] |
| `pedido_por` | [[usuario]] | ↗ 01 | no | [[cierre_aviso_incidente.pedido_por → usuario]] |
| `resuelto_por` | [[usuario]] | ↗ 01 | sí | [[cierre_aviso_incidente.resuelto_por → usuario]] |

## Entidades vecinas

[[incidente_seguridad]] · [[usuario]]

## Ver también

- Justificación de negocio: [[12_cumplimiento_asfi]]
- Diagramas: `docs/entidades/12_cumplimiento_asfi.puml`
- Índice: [[_Entidades]] · [[Index]]
