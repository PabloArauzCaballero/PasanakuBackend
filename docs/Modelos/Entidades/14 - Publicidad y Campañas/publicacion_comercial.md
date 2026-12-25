---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: publicacion_comercial
clase: PublicacionComercial
modulo: "14 — Publicidad y Campañas"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 13
fk_salientes: 3
fk_entrantes: 5
append_only: false
---

# `publicacion_comercial`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `PublicacionComercial` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `socio_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `pieza_creativa_id` | UUID | FK IDX | no | FK, IDX |
| `categoria_id` | UUID | FK IDX | sí | FK, IDX, NULL |
| `precio` | DECIMAL(14,2) | — | no | CK: > 0 |
| `moneda` | CHAR(3) | — | no | — |
| `entrega_estimada_dias` | SMALLINT | — | no | CK: > 0 |
| `vigente_desde` | TIMESTAMPTZ | — | no | — |
| `vigente_hasta` | TIMESTAMPTZ | — | sí | NULL |
| `estado` | VARCHAR(15) | IDX | no | CK, IDX |
| `stock_total` | INTEGER | — | sí | NULL |
| `stock_reservado` | INTEGER | — | no | — |
| `creada_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_publicacion_comercial_moneda` | CHECK | `moneda` |
| `ck_publicacion_comercial_stock` | CHECK | `stock_reservado`, `stock_total` |
| `ck_publicacion_comercial_vigencia` | CHECK | `vigente_desde`, `vigente_hasta` |
| `ix_publicacion_comercial_catalogo` | INDEX parcial | expresión |
| `ix_publicacion_comercial_categoria_catalogo` | INDEX parcial | expresión |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `categoria_id` | [[categoria_comercial]] | 14 | sí | [[publicacion_comercial.categoria_id → categoria_comercial]] |
| `pieza_creativa_id` | [[pieza_creativa]] | 14 | no | [[publicacion_comercial.pieza_creativa_id → pieza_creativa]] |
| `socio_comercial_id` | [[socio_comercial]] | 14 | no | [[publicacion_comercial.socio_comercial_id → socio_comercial]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[compra_a_aliado]] | `publicacion_comercial_id` | 14 | [[compra_a_aliado.publicacion_comercial_id → publicacion_comercial]] |
| [[fila_importacion_catalogo]] | `publicacion_comercial_id` | 14 | [[fila_importacion_catalogo.publicacion_comercial_id → publicacion_comercial]] |
| [[publicacion_guardada]] | `publicacion_comercial_id` | 14 | [[publicacion_guardada.publicacion_comercial_id → publicacion_comercial]] |
| [[publicacion_imagen]] | `publicacion_comercial_id` | 14 | [[publicacion_imagen.publicacion_comercial_id → publicacion_comercial]] |
| [[resena_compra]] | `publicacion_comercial_id` | 14 | [[resena_compra.publicacion_comercial_id → publicacion_comercial]] |

## Entidades vecinas

[[categoria_comercial]] · [[compra_a_aliado]] · [[fila_importacion_catalogo]] · [[pieza_creativa]] · [[publicacion_guardada]] · [[publicacion_imagen]] · [[resena_compra]] · [[socio_comercial]]

## Notas del modelo

> Catalogo de aliados (M16 sobre M14, docs/planes/21 §1.1):
> lo que un socio comercial ACTIVO ofrece con precio.
> Titulo, texto e imagen son los de su pieza_creativa
> APROBADA: la moderacion previa vale tambien aca.
> Se muestra si estado = PUBLICADA y vigente_desde <=
> ahora < vigente_hasta (NULL = sin fin). CHECK
> ck_publicacion_comercial_vigencia (R-PUB-07). Stock:
> stock_total NULL = sin tope; 0 <= stock_reservado <=
> stock_total (R-PUB-08).

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
