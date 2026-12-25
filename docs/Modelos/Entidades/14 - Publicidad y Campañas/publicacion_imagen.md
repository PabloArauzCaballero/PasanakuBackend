---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: publicacion_imagen
clase: PublicacionImagen
modulo: "14 — Publicidad y Campañas"
clave_primaria: [id]
columnas: 7
fk_salientes: 2
fk_entrantes: 0
append_only: false
---

# `publicacion_imagen`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `PublicacionImagen`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `publicacion_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `pieza_creativa_id` | UUID | FK UQ | no | FK, UQ |
| `orden` | SMALLINT | — | no | — |
| `texto_alternativo` | VARCHAR(160) | — | sí | NULL |
| `creada_en` | TIMESTAMPTZ | — | no | — |
| `quitada_en` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_publicacion_imagen_orden` | CHECK | `orden` |
| `uq_publicacion_imagen_orden` | EXCLUDE | `orden`, `publicacion_comercial_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `pieza_creativa_id` | [[pieza_creativa]] | 14 | no | [[publicacion_imagen.pieza_creativa_id → pieza_creativa]] |
| `publicacion_comercial_id` | [[publicacion_comercial]] | 14 | no | [[publicacion_imagen.publicacion_comercial_id → publicacion_comercial]] |

## Entidades vecinas

[[pieza_creativa]] · [[publicacion_comercial]]

## Notas del modelo

> E3 (CU-147): cada foto adicional es su propia pieza
> creativa, con su moderacion (R-PUB-04). La portada
> sigue siendo publicacion_comercial.pieza_creativa_id.

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
