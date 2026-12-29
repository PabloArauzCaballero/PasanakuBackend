---
tags:
  - entidad
  - modulo/08-garantia-incumplimiento-cobranza-y-sanciones
  - append-only
tabla: propuesta_de_anulacion
modulo: "08 — Garantía, Incumplimiento, Cobranza y Sanciones"
clave_primaria: [id]
columnas: 6
fk_salientes: 2
fk_entrantes: 1
append_only: true
---

# `propuesta_de_anulacion`

> Módulo [[08_garantia_incumplimiento|08 — Garantía, Incumplimiento, Cobranza y Sanciones]] · **append-only** (sin `UPDATE`/`DELETE`)

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `registro_id` | UUID | FK IDX | no | FK, IDX |
| `numero` | SMALLINT | — | no | — |
| `motivo` | VARCHAR(300) | — | no | — |
| `propuesta_por` | UUID | FK | no | FK |
| `propuesta_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_propuesta_de_anulacion_motivo` | CHECK | `motivo` |
| `uq_propuesta_de_anulacion_numero` | UNIQUE | `registro_id`, `numero` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `propuesta_por` | [[usuario]] | ↗ 01 | no | [[propuesta_de_anulacion.propuesta_por → usuario]] |
| `registro_id` | [[registro_incumplimiento]] | 08 | no | [[propuesta_de_anulacion.registro_id → registro_incumplimiento]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[decision_de_anulacion]] | `propuesta_de_anulacion_id` | 08 | [[decision_de_anulacion.propuesta_de_anulacion_id → propuesta_de_anulacion]] |

## Entidades vecinas

[[decision_de_anulacion]] · [[registro_incumplimiento]] · [[usuario]]

## Ver también

- Justificación de negocio: [[08_garantia_incumplimiento]]
- Diagramas: `docs/entidades/08_garantia_incumplimiento.puml`
- Índice: [[_Entidades]] · [[Index]]
