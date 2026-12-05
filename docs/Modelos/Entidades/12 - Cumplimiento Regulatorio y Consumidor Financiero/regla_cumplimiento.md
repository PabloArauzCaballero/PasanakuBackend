---
tags:
  - entidad
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
tabla: regla_cumplimiento
clase: ReglaCumplimiento
modulo: "12 — Cumplimiento Regulatorio y Consumidor Financiero"
estereotipo: Política configurable
clave_primaria: [id]
columnas: 10
fk_salientes: 0
fk_entrantes: 1
append_only: false
---

# `regla_cumplimiento`

> Módulo [[12_cumplimiento_asfi|12 — Cumplimiento Regulatorio y Consumidor Financiero]] · clase `ReglaCumplimiento` · Política configurable

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `codigo` | VARCHAR(40) | UQ | no | UQ |
| `descripcion` | VARCHAR(300) | — | no | — |
| `categoria` | VARCHAR(25) | — | no | CK |
| `expresion` | VARCHAR(400) | — | no | — |
| `umbral` | DECIMAL(16,2) | — | sí | NULL |
| `ventana_horas` | SMALLINT | — | sí | NULL |
| `severidad` | VARCHAR(10) | — | no | CK |
| `accion_automatica` | VARCHAR(20) | — | no | CK |
| `activa` | BOOLEAN | — | no | — |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[alerta_cumplimiento]] | `regla_id` | 12 | [[alerta_cumplimiento.regla_id → regla_cumplimiento]] |

## Entidades vecinas

[[alerta_cumplimiento]]

## Ver también

- Justificación de negocio: [[12_cumplimiento_asfi]]
- Diagramas: `docs/entidades/12_cumplimiento_asfi.puml`
- Índice: [[_Entidades]] · [[Index]]
