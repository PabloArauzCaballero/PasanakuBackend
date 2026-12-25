---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
origen: paquete_asignado_socio
columna: socio_comercial_id
destino: socio_comercial
modulo_origen: "14"
modulo_destino: "14"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# paquete_asignado_socio.socio_comercial_id → socio_comercial

> **[[paquete_asignado_socio]]** `.socio_comercial_id` → **[[socio_comercial]]**

| | |
| --- | --- |
| Entidad origen | [[paquete_asignado_socio]] (módulo 14) |
| Entidad destino | [[socio_comercial]] (módulo 14) |
| Columna | `socio_comercial_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "opera con" |

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[14_publicidad_campanas]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
