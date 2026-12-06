---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
origen: fila_importacion_catalogo
columna: publicacion_comercial_id
destino: publicacion_comercial
modulo_origen: "14"
modulo_destino: "14"
cross_modulo: false
opcional: true
cardinalidad: "uno a muchos, origen opcional"
---

# fila_importacion_catalogo.publicacion_comercial_id → publicacion_comercial

> **[[fila_importacion_catalogo]]** `.publicacion_comercial_id` → **[[publicacion_comercial]]**

| | |
| --- | --- |
| Entidad origen | [[fila_importacion_catalogo]] (módulo 14) |
| Entidad destino | [[publicacion_comercial]] (módulo 14) |
| Columna | `publicacion_comercial_id` — UUID |
| Cardinalidad | uno a muchos, origen opcional |
| Obligatoria | no (admite NULL) |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "nace de" |

> [!note] Opcional
> La columna admite `NULL`: la relación puede no existir. Conviene revisar en la ficha de negocio qué significa su ausencia.

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[14_publicidad_campanas]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
