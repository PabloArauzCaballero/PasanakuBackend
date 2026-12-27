---
tags:
  - entidad
  - modulo/09-auditoria-reportes-y-cumplimiento
tabla: elemento_catalogo_operativo
modulo: "09 — Auditoría, Reportes y Cumplimiento"
clave_primaria: [id]
columnas: 14
fk_salientes: 2
fk_entrantes: 0
append_only: false
---

# `elemento_catalogo_operativo`

> Módulo [[09_auditoria_reportes|09 — Auditoría, Reportes y Cumplimiento]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `catalogo_operativo_id` | UUID | FK IDX | no | FK, IDX |
| `clave` | VARCHAR(40) | UQ | no | UQ+catalogo_operativo_id |
| `codigo` | VARCHAR(60) | UQ | no | UQ+catalogo_operativo_id |
| `nombre` | VARCHAR(120) | — | no | — |
| `descripcion` | VARCHAR(400) | — | no | — |
| `activo` | BOOLEAN | — | no | — |
| `orden` | INTEGER | — | no | CK: >= 0 |
| `atributos` | JSONB | — | sí | NULL |
| `vigente_desde` | TIMESTAMPTZ | — | no | — |
| `actualizado_en` | TIMESTAMPTZ | — | no | — |
| `actualizado_por` | UUID | FK | sí | FK, NULL |
| `dado_de_baja_en` | TIMESTAMPTZ | — | sí | NULL |
| `version` | INTEGER | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `actualizado_por` | [[usuario]] | ↗ 01 | sí | [[elemento_catalogo_operativo.actualizado_por → usuario]] |
| `catalogo_operativo_id` | [[catalogo_operativo]] | 09 | no | [[elemento_catalogo_operativo.catalogo_operativo_id → catalogo_operativo]] |

## Entidades vecinas

[[catalogo_operativo]] · [[usuario]]

## Ver también

- Justificación de negocio: [[09_auditoria_reportes]]
- Diagramas: `docs/entidades/09_auditoria_reportes.puml`
- Índice: [[_Entidades]] · [[Index]]
