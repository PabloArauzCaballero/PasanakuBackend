---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
origen: publicacion_comercial
columna: categoria_id
destino: categoria_comercial
modulo_origen: "14"
modulo_destino: "14"
cross_modulo: false
opcional: true
cardinalidad: "uno a muchos, origen opcional"
---

# publicacion_comercial.categoria_id → categoria_comercial

> **[[publicacion_comercial]]** `.categoria_id` → **[[categoria_comercial]]**

| | |
| --- | --- |
| Entidad origen | [[publicacion_comercial]] (módulo 14) |
| Entidad destino | [[categoria_comercial]] (módulo 14) |
| Columna | `categoria_id` — UUID |
| Cardinalidad | uno a muchos, origen opcional |
| Obligatoria | no (admite NULL) |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "clasifica" |

> [!note] Opcional
> La columna admite `NULL`: la relación puede no existir. Conviene revisar en la ficha de negocio qué significa su ausencia.

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[14_publicidad_campanas]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
