---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: paquete_socio_categoria
clase: PaqueteSocioCategoria
modulo: "14 — Publicidad y Campañas"
clave_primaria: [id]
columnas: 5
fk_salientes: 2
fk_entrantes: 0
append_only: false
---

# `paquete_socio_categoria`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `PaqueteSocioCategoria`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `paquete_socio_id` | UUID | FK IDX | no | FK, IDX |
| `categoria_id` | UUID | FK IDX | no | FK, IDX |
| `agregada_en` | TIMESTAMPTZ | — | no | — |
| `retirada_en` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `uq_paquete_socio_categoria_vigente` | UNIQUE parcial | `paquete_socio_id`, `categoria_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `categoria_id` | [[categoria_comercial]] | 14 | no | [[paquete_socio_categoria.categoria_id → categoria_comercial]] |
| `paquete_socio_id` | [[paquete_socio]] | 14 | no | [[paquete_socio_categoria.paquete_socio_id → paquete_socio]] |

## Entidades vecinas

[[categoria_comercial]] · [[paquete_socio]]

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
