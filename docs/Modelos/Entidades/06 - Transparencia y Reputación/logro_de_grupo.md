---
tags:
  - entidad
  - modulo/06-transparencia-y-reputacion
tabla: logro_de_grupo
clase: LogroDeGrupo
modulo: "06 — Transparencia y Reputación"
clave_primaria: [id]
columnas: 6
fk_salientes: 0
fk_entrantes: 0
append_only: false
---

# `logro_de_grupo`

> Módulo [[06_transparencia_reputacion|06 — Transparencia y Reputación]] · clase `LogroDeGrupo`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `grupo_id` | UUID | IDX | no | IDX |
| `ciclo` | SMALLINT | — | no | CK: > 0 |
| `tipo` | VARCHAR(20) | — | no | CK |
| `clave_idempotencia` | VARCHAR(100) | UQ | no | UQ |
| `otorgado_en` | TIMESTAMPTZ | — | no | — |

## Ver también

- Justificación de negocio: [[06_transparencia_reputacion]]
- Diagramas: `docs/entidades/06_transparencia_reputacion.puml`
- Índice: [[_Entidades]] · [[Index]]
