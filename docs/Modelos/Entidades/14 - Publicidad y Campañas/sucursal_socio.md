---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: sucursal_socio
clase: SucursalSocio
modulo: "14 — Publicidad y Campañas"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 13
fk_salientes: 1
fk_entrantes: 2
append_only: false
---

# `sucursal_socio`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `SucursalSocio` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `socio_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `nombre` | VARCHAR(80) | — | no | — |
| `direccion` | VARCHAR(250) | — | no | — |
| `ciudad` | VARCHAR(60) | — | no | — |
| `referencia` | VARCHAR(200) | — | sí | NULL |
| `latitud` | DECIMAL(8,6) | — | no | — |
| `longitud` | DECIMAL(9,6) | — | no | — |
| `horario` | JSONB | — | no | — |
| `estado` | VARCHAR(10) | IDX | no | CK, IDX |
| `clave_idempotencia` | VARCHAR(100) | UQ | no | UQ |
| `creada_en` | TIMESTAMPTZ | — | no | — |
| `actualizada_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_sucursal_socio_horario` | CHECK | `horario` |
| `ck_sucursal_socio_ubicacion` | CHECK | `latitud`, `longitud` |
| `ix_sucursal_socio_ubicacion` | INDEX parcial | `latitud`, `longitud` |
| `uq_sucursal_socio_nombre` | UNIQUE | expresión |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `socio_comercial_id` | [[socio_comercial]] | 14 | no | [[sucursal_socio.socio_comercial_id → socio_comercial]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[compra_a_aliado]] | `sucursal_socio_id` | 14 | [[compra_a_aliado.sucursal_socio_id → sucursal_socio]] |
| [[sucursal_usuario_socio]] | `sucursal_socio_id` | 14 | [[sucursal_usuario_socio.sucursal_socio_id → sucursal_socio]] |

## Entidades vecinas

[[compra_a_aliado]] · [[socio_comercial]] · [[sucursal_usuario_socio]]

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
