---
tags:
  - entidad
  - modulo/09-auditoria-reportes-y-cumplimiento
tabla: catalogo_operativo
modulo: "09 — Auditoría, Reportes y Cumplimiento"
clave_primaria: [id]
columnas: 12
fk_salientes: 0
fk_entrantes: 1
append_only: false
---

# `catalogo_operativo`

> Módulo [[09_auditoria_reportes|09 — Auditoría, Reportes y Cumplimiento]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `codigo` | VARCHAR(50) | UQ | no | UQ |
| `nombre` | VARCHAR(120) | — | no | — |
| `dueno` | VARCHAR(80) | — | no | — |
| `version` | VARCHAR(20) | — | no | — |
| `estado` | VARCHAR(15) | — | no | CK: VIGENTE | EN_REVISION | OBSOLETO |
| `descripcion` | VARCHAR(400) | — | no | — |
| `tabla_fisica` | VARCHAR(80) | — | no | — |
| `base_normativa` | VARCHAR(200) | — | no | — |
| `origen` | VARCHAR(15) | — | no | CK: OFICIAL | INTERNO |
| `procedencia` | VARCHAR(300) | — | no | — |
| `vigente_desde` | TIMESTAMPTZ | — | no | — |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[elemento_catalogo_operativo]] | `catalogo_operativo_id` | 09 | [[elemento_catalogo_operativo.catalogo_operativo_id → catalogo_operativo]] |

## Entidades vecinas

[[elemento_catalogo_operativo]]

## Ver también

- Justificación de negocio: [[09_auditoria_reportes]]
- Diagramas: `docs/entidades/09_auditoria_reportes.puml`
- Índice: [[_Entidades]] · [[Index]]
