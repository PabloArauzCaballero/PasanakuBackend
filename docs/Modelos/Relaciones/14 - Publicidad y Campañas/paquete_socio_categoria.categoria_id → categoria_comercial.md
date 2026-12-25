---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
origen: paquete_socio_categoria
columna: categoria_id
destino: categoria_comercial
modulo_origen: "14"
modulo_destino: "14"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# paquete_socio_categoria.categoria_id → categoria_comercial

> **[[paquete_socio_categoria]]** `.categoria_id` → **[[categoria_comercial]]**

| | |
| --- | --- |
| Entidad origen | [[paquete_socio_categoria]] (módulo 14) |
| Entidad destino | [[categoria_comercial]] (módulo 14) |
| Columna | `categoria_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "se vende en" |

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[14_publicidad_campanas]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
