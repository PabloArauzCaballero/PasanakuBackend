---
tags:
  - entidad
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
tabla: titular_afectado
clase: TitularAfectado
modulo: "12 — Cumplimiento Regulatorio y Consumidor Financiero"
clave_primaria: [id]
columnas: 9
fk_salientes: 4
fk_entrantes: 0
append_only: false
---

# `titular_afectado`

> Módulo [[12_cumplimiento_asfi|12 — Cumplimiento Regulatorio y Consumidor Financiero]] · clase `TitularAfectado`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `lista_afectados_incidente_id` | UUID | FK IDX | no | FK, IDX |
| `incidente_seguridad_id` | UUID | FK IDX | no | FK, IDX |
| `usuario_id` | UUID | FK IDX | no | FK, IDX, M1 |
| `descartado` | BOOLEAN | — | no | — |
| `avisado_en` | TIMESTAMPTZ | — | sí | NULL |
| `avisado_a_mano_en` | TIMESTAMPTZ | — | sí | NULL |
| `avisado_a_mano_por` | UUID | FK | sí | FK, NULL, M1 |
| `avisado_a_mano_medio` | VARCHAR(12) | — | sí | NULL, CK |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_titular_avisado_a_mano` | CHECK | `avisado_a_mano_en`, `avisado_a_mano_medio`, `avisado_a_mano_por` |
| `uq_titular_afectado_persona` | UNIQUE parcial | `incidente_seguridad_id`, `usuario_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `avisado_a_mano_por` | [[usuario]] | ↗ 01 | sí | [[titular_afectado.avisado_a_mano_por → usuario]] |
| `incidente_seguridad_id` | [[incidente_seguridad]] | 12 | no | [[titular_afectado.incidente_seguridad_id → incidente_seguridad]] |
| `lista_afectados_incidente_id` | [[lista_afectados_incidente]] | 12 | no | [[titular_afectado.lista_afectados_incidente_id → lista_afectados_incidente]] |
| `usuario_id` | [[usuario]] | ↗ 01 | no | [[titular_afectado.usuario_id → usuario]] |

## Entidades vecinas

[[incidente_seguridad]] · [[lista_afectados_incidente]] · [[usuario]]

## Ver también

- Justificación de negocio: [[12_cumplimiento_asfi]]
- Diagramas: `docs/entidades/12_cumplimiento_asfi.puml`
- Índice: [[_Entidades]] · [[Index]]
