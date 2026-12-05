---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
origen: fila_importacion_catalogo
columna: importacion_catalogo_id
destino: importacion_catalogo
modulo_origen: "14"
modulo_destino: "14"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (1..N)"
---

# fila_importacion_catalogo.importacion_catalogo_id → importacion_catalogo

> **[[fila_importacion_catalogo]]** `.importacion_catalogo_id` → **[[importacion_catalogo]]**

| | |
| --- | --- |
| Entidad origen | [[fila_importacion_catalogo]] (módulo 14) |
| Entidad destino | [[importacion_catalogo]] (módulo 14) |
| Columna | `importacion_catalogo_id` — UUID |
| Cardinalidad | uno a muchos (1..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "contiene" |

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[14_publicidad_campanas]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
