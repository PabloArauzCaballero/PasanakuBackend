---
tags:
  - entidad
  - modulo/09-auditoria-reportes-y-cumplimiento
tabla: tablero
clase: Tablero
modulo: "09 — Auditoría, Reportes y Cumplimiento"
estereotipo: Política configurable
clave_primaria: [id]
columnas: 8
fk_salientes: 0
fk_entrantes: 2
append_only: false
---

# `tablero`

> Módulo [[09_auditoria_reportes|09 — Auditoría, Reportes y Cumplimiento]] · clase `Tablero` · Política configurable

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `dueno_id` | UUID | UQ IDX | no | UQ+clave_idempotencia, IDX |
| `nombre` | VARCHAR(60) | — | no | — |
| `granularidad` | VARCHAR(5) | — | no | CK |
| `clave_idempotencia` | UUID | — | no | — |
| `creado_en` | TIMESTAMPTZ | — | no | — |
| `actualizado_en` | TIMESTAMPTZ | — | no | — |
| `version` | INTEGER | — | no | — |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[area_de_tablero]] | `tablero_id` | 09 | [[area_de_tablero.tablero_id → tablero]] |
| [[tarjeta_de_tablero]] | `tablero_id` | 09 | [[tarjeta_de_tablero.tablero_id → tablero]] |

## Entidades vecinas

[[area_de_tablero]] · [[tarjeta_de_tablero]]

## Notas del modelo

> El ARMADO de un tablero: que indicadores, en que orden y con que grafico. Nunca guarda valores
> ni permisos: cada lectura pasa por CU-98, que decide que ve quien pregunta (ADR-098).

## Ver también

- Justificación de negocio: [[09_auditoria_reportes]]
- Diagramas: `docs/entidades/09_auditoria_reportes.puml`
- Índice: [[_Entidades]] · [[Index]]
