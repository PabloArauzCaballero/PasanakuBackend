---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: sucursal_usuario_socio
clase: SucursalUsuarioSocio
modulo: "14 — Publicidad y Campañas"
clave_primaria: [id]
columnas: 7
fk_salientes: 4
fk_entrantes: 0
append_only: false
---

# `sucursal_usuario_socio`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `SucursalUsuarioSocio`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `representante_socio_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `sucursal_socio_id` | UUID | FK IDX | no | FK, IDX |
| `otorgado_por` | UUID | FK | no | FK |
| `otorgado_en` | TIMESTAMPTZ | — | no | — |
| `revocado_por` | UUID | FK | sí | FK, NULL |
| `revocado_en` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_sucursal_usuario_socio_revocacion` | CHECK | `revocado_en`, `revocado_por` |
| `uq_sucursal_usuario_socio_vigente` | UNIQUE parcial | `representante_socio_comercial_id`, `sucursal_socio_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `otorgado_por` | [[usuario]] | ↗ 01 | no | [[sucursal_usuario_socio.otorgado_por → usuario]] |
| `representante_socio_comercial_id` | [[representante_socio_comercial]] | 14 | no | [[sucursal_usuario_socio.representante_socio_comercial_id → representante_socio_comercial]] |
| `revocado_por` | [[usuario]] | ↗ 01 | sí | [[sucursal_usuario_socio.revocado_por → usuario]] |
| `sucursal_socio_id` | [[sucursal_socio]] | 14 | no | [[sucursal_usuario_socio.sucursal_socio_id → sucursal_socio]] |

## Entidades vecinas

[[representante_socio_comercial]] · [[sucursal_socio]] · [[usuario]]

## Notas del modelo

> E7: las sucursales de un usuario con alcance ELEGIDAS.
> La base exige que la sucursal sea del mismo negocio que
> el usuario (R-PUB-33).

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
