---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: paquete_asignado_socio
clase: PaqueteAsignadoSocio
modulo: "14 — Publicidad y Campañas"
clave_primaria: [id]
columnas: 8
fk_salientes: 3
fk_entrantes: 0
append_only: false
---

# `paquete_asignado_socio`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `PaqueteAsignadoSocio`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `socio_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `paquete_socio_id` | UUID | FK IDX | no | FK, IDX |
| `asignado_por` | UUID | FK | sí | FK, NULL |
| `motivo` | VARCHAR(300) | — | sí | NULL |
| `clave_idempotencia` | VARCHAR(100) | UQ | no | UQ |
| `vigente_desde` | TIMESTAMPTZ | — | no | — |
| `vigente_hasta` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_paquete_asignado_socio_vigencia` | CHECK | `vigente_desde`, `vigente_hasta` |
| `uq_paquete_asignado_socio_vigente` | UNIQUE parcial | `socio_comercial_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `asignado_por` | [[usuario]] | ↗ 01 | sí | [[paquete_asignado_socio.asignado_por → usuario]] |
| `paquete_socio_id` | [[paquete_socio]] | 14 | no | [[paquete_asignado_socio.paquete_socio_id → paquete_socio]] |
| `socio_comercial_id` | [[socio_comercial]] | 14 | no | [[paquete_asignado_socio.socio_comercial_id → socio_comercial]] |

## Entidades vecinas

[[paquete_socio]] · [[socio_comercial]] · [[usuario]]

## Notas del modelo

> E7: el paquete vigente del socio. Uno solo a la vez, y
> solo con el socio ACTIVO (R-PUB-31). Los topes los exige
> la base (R-PUB-32).

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
