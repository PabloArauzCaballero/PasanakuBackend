---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
origen: linea_factura_publicidad
columna: factura_publicidad_id
destino: factura_publicidad
modulo_origen: "14"
modulo_destino: "14"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (1..N)"
---

# linea_factura_publicidad.factura_publicidad_id → factura_publicidad

> **[[linea_factura_publicidad]]** `.factura_publicidad_id` → **[[factura_publicidad]]**

| | |
| --- | --- |
| Entidad origen | [[linea_factura_publicidad]] (módulo 14) |
| Entidad destino | [[factura_publicidad]] (módulo 14) |
| Columna | `factura_publicidad_id` — UUID |
| Cardinalidad | uno a muchos (1..N) |
| Obligatoria | sí |
| Uno a uno | sí (columna UNIQUE) |
| Cruza módulos | no |
| Semántica | "detalla" |

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[14_publicidad_campanas]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
