---
tags:
  - entidad
  - modulo/08-garantia-incumplimiento-cobranza-y-sanciones
  - append-only
tabla: decision_de_anulacion
modulo: "08 — Garantía, Incumplimiento, Cobranza y Sanciones"
clave_primaria: [id]
columnas: 6
fk_salientes: 3
fk_entrantes: 0
append_only: true
---

# `decision_de_anulacion`

> Módulo [[08_garantia_incumplimiento|08 — Garantía, Incumplimiento, Cobranza y Sanciones]] · **append-only** (sin `UPDATE`/`DELETE`)

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `propuesta_de_anulacion_id` | UUID | FK UQ | no | FK, UQ |
| `decision` | VARCHAR(12) | — | no | CK |
| `propuesta_por` | UUID | FK | no | FK |
| `decidida_por` | UUID | FK | no | FK |
| `decidida_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_decision_de_anulacion_dos_personas` | CHECK | `decidida_por`, `decision`, `propuesta_por` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `decidida_por` | [[usuario]] | ↗ 01 | no | [[decision_de_anulacion.decidida_por → usuario]] |
| `propuesta_de_anulacion_id` | [[propuesta_de_anulacion]] | 08 | no | [[decision_de_anulacion.propuesta_de_anulacion_id → propuesta_de_anulacion]] |
| `propuesta_por` | [[usuario]] | ↗ 01 | no | [[decision_de_anulacion.propuesta_por → usuario]] |

## Entidades vecinas

[[propuesta_de_anulacion]] · [[usuario]]

## Ver también

- Justificación de negocio: [[08_garantia_incumplimiento]]
- Diagramas: `docs/entidades/08_garantia_incumplimiento.puml`
- Índice: [[_Entidades]] · [[Index]]
