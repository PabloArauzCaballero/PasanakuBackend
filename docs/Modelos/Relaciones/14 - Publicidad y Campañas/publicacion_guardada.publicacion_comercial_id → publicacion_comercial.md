---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
origen: publicacion_guardada
columna: publicacion_comercial_id
destino: publicacion_comercial
modulo_origen: "14"
modulo_destino: "14"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# publicacion_guardada.publicacion_comercial_id → publicacion_comercial

> **[[publicacion_guardada]]** `.publicacion_comercial_id` → **[[publicacion_comercial]]**

| | |
| --- | --- |
| Entidad origen | [[publicacion_guardada]] (módulo 14) |
| Entidad destino | [[publicacion_comercial]] (módulo 14) |
| Columna | `publicacion_comercial_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "se guarda en" |

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[14_publicidad_campanas]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
