---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: sugerencia_socio
clase: SugerenciaSocio
modulo: "14 — Publicidad y Campañas"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 11
fk_salientes: 3
fk_entrantes: 0
append_only: false
---

# `sugerencia_socio`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `SugerenciaSocio` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `socio_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `compra_a_aliado_id` | UUID | FK IDX | no | FK, IDX |
| `sugerida_por` | UUID | FK IDX | no | FK, IDX |
| `tipo` | VARCHAR(10) | — | no | CK |
| `estrellas` | SMALLINT | — | no | CK: 1-5 |
| `texto` | VARCHAR(1000) | — | no | — |
| `texto_filtrado` | BOOLEAN | — | no | — |
| `estado` | VARCHAR(10) | IDX | no | CK, IDX |
| `clave_idempotencia` | VARCHAR(100) | UQ | no | UQ |
| `creada_en` | TIMESTAMPTZ | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `compra_a_aliado_id` | [[compra_a_aliado]] | 14 | no | [[sugerencia_socio.compra_a_aliado_id → compra_a_aliado]] |
| `socio_comercial_id` | [[socio_comercial]] | 14 | no | [[sugerencia_socio.socio_comercial_id → socio_comercial]] |
| `sugerida_por` | [[usuario]] | ↗ 01 | no | [[sugerencia_socio.sugerida_por → usuario]] |

## Entidades vecinas

[[compra_a_aliado]] · [[socio_comercial]] · [[usuario]]

## Notas del modelo

> MKT Ola 1 (H1.S4, D1): sugerencia cliente -> socio
> con 1..5 estrellas. La habilita una compra entregada
> del mismo socio y de quien sugiere (R-PUB-11).

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
