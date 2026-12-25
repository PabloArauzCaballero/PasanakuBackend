---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: posible_vinculo_negocio
clase: PosibleVinculoNegocio
modulo: "14 — Publicidad y Campañas"
clave_primaria: [id]
columnas: 10
fk_salientes: 4
fk_entrantes: 0
append_only: false
---

# `posible_vinculo_negocio`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `PosibleVinculoNegocio`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `socio_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `beneficiario_final_socio_id` | UUID | FK IDX | no | FK, IDX |
| `persona_id` | UUID | FK IDX | no | FK, IDX |
| `parecido` | VARCHAR(10) | — | no | CK |
| `estado` | VARCHAR(15) | — | no | CK |
| `abierto_en` | TIMESTAMPTZ | — | no | — |
| `resuelto_por` | UUID | FK | sí | FK, NULL |
| `motivo` | VARCHAR(500) | — | sí | NULL |
| `resuelto_en` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_posible_vinculo_negocio_resuelto` | CHECK | `estado`, `motivo`, `persona_id`, `resuelto_en`, `resuelto_por` |
| `ix_posible_vinculo_negocio_abiertos` | INDEX parcial | `abierto_en`, `id` |
| `uq_posible_vinculo_negocio` | UNIQUE | `beneficiario_final_socio_id`, `persona_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `beneficiario_final_socio_id` | [[beneficiario_final_socio]] | 14 | no | [[posible_vinculo_negocio.beneficiario_final_socio_id → beneficiario_final_socio]] |
| `persona_id` | [[usuario]] | ↗ 01 | no | [[posible_vinculo_negocio.persona_id → usuario]] |
| `resuelto_por` | [[usuario]] | ↗ 01 | sí | [[posible_vinculo_negocio.resuelto_por → usuario]] |
| `socio_comercial_id` | [[socio_comercial]] | 14 | no | [[posible_vinculo_negocio.socio_comercial_id → socio_comercial]] |

## Entidades vecinas

[[beneficiario_final_socio]] · [[socio_comercial]] · [[usuario]]

## Notas del modelo

> E7: si alguien del equipo es el dueno declarado. Uno
> por persona y dueno; lo resuelve otra persona de
> cumplimiento, con el documento (R-PUB-35).

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
