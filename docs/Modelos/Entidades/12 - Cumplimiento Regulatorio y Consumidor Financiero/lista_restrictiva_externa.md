---
tags:
  - entidad
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
tabla: lista_restrictiva_externa
clase: ListaRestrictivaExterna
modulo: "12 — Cumplimiento Regulatorio y Consumidor Financiero"
clave_primaria: [id]
columnas: 5
fk_salientes: 0
fk_entrantes: 1
append_only: false
---

# `lista_restrictiva_externa`

> Módulo [[12_cumplimiento_asfi|12 — Cumplimiento Regulatorio y Consumidor Financiero]] · clase `ListaRestrictivaExterna`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `nombre_lista` | VARCHAR(30) | UQ | no | UQ+version |
| `version` | VARCHAR(20) | — | no | — |
| `fecha_actualizacion` | DATE | — | no | — |
| `registros` | INTEGER | — | no | — |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[coincidencia_lista]] | `lista_id` | 12 | [[coincidencia_lista.lista_id → lista_restrictiva_externa]] |

## Entidades vecinas

[[coincidencia_lista]]

## Ver también

- Justificación de negocio: [[12_cumplimiento_asfi]]
- Diagramas: `docs/entidades/12_cumplimiento_asfi.puml`
- Índice: [[_Entidades]] · [[Index]]
