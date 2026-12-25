---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
origen: publicacion_imagen
columna: pieza_creativa_id
destino: pieza_creativa
modulo_origen: "14"
modulo_destino: "14"
cross_modulo: false
opcional: false
cardinalidad: "uno a uno opcional"
---

# publicacion_imagen.pieza_creativa_id → pieza_creativa

> **[[publicacion_imagen]]** `.pieza_creativa_id` → **[[pieza_creativa]]**

| | |
| --- | --- |
| Entidad origen | [[publicacion_imagen]] (módulo 14) |
| Entidad destino | [[pieza_creativa]] (módulo 14) |
| Columna | `pieza_creativa_id` — UUID |
| Cardinalidad | uno a uno opcional |
| Obligatoria | sí |
| Uno a uno | sí (columna UNIQUE) |
| Cruza módulos | no |
| Semántica | "es la foto de" |

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[14_publicidad_campanas]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
