---
tags:
  - entidad
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
tabla: lista_afectados_incidente
clase: ListaAfectadosIncidente
modulo: "12 — Cumplimiento Regulatorio y Consumidor Financiero"
clave_primaria: [id]
columnas: 10
fk_salientes: 3
fk_entrantes: 1
append_only: false
---

# `lista_afectados_incidente`

> Módulo [[12_cumplimiento_asfi|12 — Cumplimiento Regulatorio y Consumidor Financiero]] · clase `ListaAfectadosIncidente`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `incidente_seguridad_id` | UUID | FK IDX | no | FK, IDX |
| `estado` | VARCHAR(10) | — | no | CK |
| `cantidad` | INTEGER | — | no | — |
| `tipos_de_dato` | VARCHAR(120) | — | no | — |
| `datos_desde` | DATE | — | sí | NULL |
| `cargada_por` | UUID | FK | no | FK, M1 |
| `cargada_en` | TIMESTAMPTZ | — | no | — |
| `resuelta_por` | UUID | FK | sí | FK, NULL, M1 |
| `resuelta_en` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_lista_afectados_cantidad` | CHECK | `cantidad` |
| `ck_lista_afectados_resolucion` | CHECK | `estado`, `resuelta_en`, `resuelta_por` |
| `ck_lista_afectados_segunda_persona` | CHECK | `cargada_por`, `estado`, `resuelta_por` |
| `ck_lista_afectados_tipos` | CHECK | `tipos_de_dato` |
| `uq_lista_afectados_por_confirmar` | UNIQUE parcial | `incidente_seguridad_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `cargada_por` | [[usuario]] | ↗ 01 | no | [[lista_afectados_incidente.cargada_por → usuario]] |
| `incidente_seguridad_id` | [[incidente_seguridad]] | 12 | no | [[lista_afectados_incidente.incidente_seguridad_id → incidente_seguridad]] |
| `resuelta_por` | [[usuario]] | ↗ 01 | sí | [[lista_afectados_incidente.resuelta_por → usuario]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[titular_afectado]] | `lista_afectados_incidente_id` | 12 | [[titular_afectado.lista_afectados_incidente_id → lista_afectados_incidente]] |

## Entidades vecinas

[[incidente_seguridad]] · [[titular_afectado]] · [[usuario]]

## Ver también

- Justificación de negocio: [[12_cumplimiento_asfi]]
- Diagramas: `docs/entidades/12_cumplimiento_asfi.puml`
- Índice: [[_Entidades]] · [[Index]]
