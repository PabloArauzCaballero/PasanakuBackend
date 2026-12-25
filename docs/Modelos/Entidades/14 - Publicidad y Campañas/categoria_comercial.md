---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: categoria_comercial
clase: CategoriaComercial
modulo: "14 — Publicidad y Campañas"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 7
fk_salientes: 0
fk_entrantes: 2
append_only: false
---

# `categoria_comercial`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `CategoriaComercial` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `codigo` | VARCHAR(40) | UQ | no | UQ |
| `nombre` | VARCHAR(60) | — | no | — |
| `orden` | SMALLINT | — | no | CK: >= 0 |
| `icono_clave` | VARCHAR(60) | — | no | — |
| `activa` | BOOLEAN | — | no | — |
| `creada_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_categoria_comercial_codigo` | CHECK | `codigo` |
| `ck_categoria_comercial_icono` | CHECK | `icono_clave` |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[paquete_socio_categoria]] | `categoria_id` | 14 | [[paquete_socio_categoria.categoria_id → categoria_comercial]] |
| [[publicacion_comercial]] | `categoria_id` | 14 | [[publicacion_comercial.categoria_id → categoria_comercial]] |

## Entidades vecinas

[[paquete_socio_categoria]] · [[publicacion_comercial]]

## Notas del modelo

> MKT Ola 1 (H1.S1): concepto codificado de las
> categorias de la tienda. codigo es estable y es la
> clave del icono 3D (icono_clave). Catalogo INTERNO
> propuesto, pendiente del OK de Pablo (A1, D7).
> publicacion_comercial.categoria_id nace NULL
> (expandir; R-PUB-09).

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
