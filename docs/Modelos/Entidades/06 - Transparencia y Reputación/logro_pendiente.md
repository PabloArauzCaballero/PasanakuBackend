---
tags:
  - entidad
  - modulo/06-transparencia-y-reputacion
tabla: logro_pendiente
modulo: "06 — Transparencia y Reputación"
clave_primaria: [id]
columnas: 9
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `logro_pendiente`

> Módulo [[06_transparencia_reputacion|06 — Transparencia y Reputación]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `grupo_id` | UUID | FK UQ | no | FK, UQ+ciclo+codigo |
| `ciclo` | SMALLINT | — | no | CK: >= 1 |
| `codigo` | VARCHAR(30) | — | no | — |
| `estado` | VARCHAR(15) | — | no | CK: PENDIENTE|OTORGADO|NO_CORRESPONDE |
| `correlation_id` | UUID | — | no | — |
| `pendiente_desde` | TIMESTAMPTZ | — | no | — |
| `revisado_en` | TIMESTAMPTZ | — | sí | NULL |
| `resuelto_en` | TIMESTAMPTZ | — | sí | NULL |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `grupo_id` | [[grupo]] | ↗ 02 | no | [[logro_pendiente.grupo_id → grupo]] |

## Entidades vecinas

[[grupo]]

## Ver también

- Justificación de negocio: [[06_transparencia_reputacion]]
- Diagramas: `docs/entidades/06_transparencia_reputacion.puml`
- Índice: [[_Entidades]] · [[Index]]
