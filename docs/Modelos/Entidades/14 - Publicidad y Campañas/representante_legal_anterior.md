---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: representante_legal_anterior
clase: RepresentanteLegalAnterior
modulo: "14 — Publicidad y Campañas"
clave_primaria: [id]
columnas: 4
fk_salientes: 2
fk_entrantes: 0
append_only: false
---

# `representante_legal_anterior`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `RepresentanteLegalAnterior`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `socio_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `representante_id` | UUID | FK | no | FK |
| `reemplazado_en` | TIMESTAMPTZ | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `representante_id` | [[usuario]] | ↗ 01 | no | [[representante_legal_anterior.representante_id → usuario]] |
| `socio_comercial_id` | [[socio_comercial]] | 14 | no | [[representante_legal_anterior.socio_comercial_id → socio_comercial]] |

## Entidades vecinas

[[socio_comercial]] · [[usuario]]

## Notas del modelo

> E7 (condicion 190): lo escribe la base cada vez
> que cambia el representante. Solo se agrega: quien
> lo fue sigue siendo parte del negocio (R-PUB-35).

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
