---
tags:
  - entidad
  - modulo/06-transparencia-y-reputacion
tabla: logro_de_grupo
modulo: "06 — Transparencia y Reputación"
clave_primaria: [id]
columnas: 6
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `logro_de_grupo`

> Módulo [[06_transparencia_reputacion|06 — Transparencia y Reputación]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `grupo_id` | UUID | FK IDX | no | FK, IDX |
| `ciclo` | SMALLINT | — | no | CK: >= 1 |
| `codigo` | VARCHAR(30) | — | no | — |
| `clave_idempotencia` | VARCHAR(100) | UQ | no | UQ |
| `otorgado_en` | TIMESTAMPTZ | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `grupo_id` | [[grupo]] | ↗ 02 | no | [[logro_de_grupo.grupo_id → grupo]] |

## Entidades vecinas

[[grupo]]

## Ver también

- Justificación de negocio: [[06_transparencia_reputacion]]
- Diagramas: `docs/entidades/06_transparencia_reputacion.puml`
- Índice: [[_Entidades]] · [[Index]]
