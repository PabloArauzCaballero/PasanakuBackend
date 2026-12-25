---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: cribado_de_socio
clase: CribadoDeSocio
modulo: "14 — Publicidad y Campañas"
clave_primaria: [id]
columnas: 14
fk_salientes: 4
fk_entrantes: 0
append_only: false
---

# `cribado_de_socio`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `CribadoDeSocio`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `socio_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `cribado_id` | UUID | UQ | no | UQ, polimorfica |
| `sobre` | VARCHAR(12) | — | no | CK |
| `nombre` | VARCHAR(150) | — | no | — |
| `documento` | VARCHAR(20) | — | no | — |
| `representante_id` | UUID | FK | sí | FK, NULL |
| `resultado` | VARCHAR(25) | — | no | CK |
| `listas_simuladas` | BOOLEAN | — | sí | NULL |
| `resuelto_por` | UUID | FK | sí | FK, NULL |
| `resuelto_en` | TIMESTAMPTZ | — | sí | NULL |
| `liberado_por` | UUID | FK | sí | FK, NULL |
| `liberado_en` | TIMESTAMPTZ | — | sí | NULL |
| `creado_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_cribado_de_socio_liberado` | CHECK | `liberado_en`, `liberado_por`, `resuelto_por`, `resultado` |
| `ix_cribado_de_socio_abiertos` | INDEX parcial | `creado_en`, `cribado_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `liberado_por` | [[usuario]] | ↗ 01 | sí | [[cribado_de_socio.liberado_por → usuario]] |
| `representante_id` | [[usuario]] | ↗ 01 | sí | [[cribado_de_socio.representante_id → usuario]] |
| `resuelto_por` | [[usuario]] | ↗ 01 | sí | [[cribado_de_socio.resuelto_por → usuario]] |
| `socio_comercial_id` | [[socio_comercial]] | 14 | no | [[cribado_de_socio.socio_comercial_id → socio_comercial]] |

## Entidades vecinas

[[socio_comercial]] · [[usuario]]

## Notas del modelo

> E7: todos los controles en listas del negocio, tambien
> los de quien ya no es su dueno o representante. Una
> coincidencia sin resolver, o confirmada y sin liberar,
> lo frena (R-PUB-35).

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
