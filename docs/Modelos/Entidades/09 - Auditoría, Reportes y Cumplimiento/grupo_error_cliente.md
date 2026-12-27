---
tags:
  - entidad
  - modulo/09-auditoria-reportes-y-cumplimiento
tabla: grupo_error_cliente
clase: GrupoErrorCliente
modulo: "09 — Auditoría, Reportes y Cumplimiento"
clave_primaria: [id]
columnas: 15
fk_salientes: 0
fk_entrantes: 1
append_only: false
---

# `grupo_error_cliente`

> Módulo [[09_auditoria_reportes|09 — Auditoría, Reportes y Cumplimiento]] · clase `GrupoErrorCliente`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `huella` | CHAR(64) | UQ | no | UQ |
| `superficie` | VARCHAR(12) | — | no | CK |
| `tipo` | VARCHAR(80) | — | no | — |
| `codigo` | VARCHAR(20) | — | sí | NULL |
| `pantalla` | VARCHAR(120) | — | no | — |
| `muestra` | TEXT | — | no | — |
| `estado` | VARCHAR(12) | IDX | no | CK, IDX |
| `veces` | BIGINT | — | no | CK: >= 0 |
| `primera_vez_en` | TIMESTAMPTZ | — | no | — |
| `ultima_vez_en` | TIMESTAMPTZ | IDX | no | IDX |
| `ultima_version` | VARCHAR(40) | — | no | — |
| `versiones_vistas` | JSONB | — | sí | NULL |
| `resuelto_en` | TIMESTAMPTZ | — | sí | NULL |
| `version` | INTEGER | — | no | — |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[sesion_error_cliente]] | `grupo_error_cliente_id` | 09 | [[sesion_error_cliente.grupo_error_cliente_id → grupo_error_cliente]] |

## Entidades vecinas

[[sesion_error_cliente]]

## Ver también

- Justificación de negocio: [[09_auditoria_reportes]]
- Diagramas: `docs/entidades/09_auditoria_reportes.puml`
- Índice: [[_Entidades]] · [[Index]]
