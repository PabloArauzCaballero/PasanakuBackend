---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
origen: paquete_asignado_socio
columna: paquete_socio_id
destino: paquete_socio
modulo_origen: "14"
modulo_destino: "14"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# paquete_asignado_socio.paquete_socio_id → paquete_socio

> **[[paquete_asignado_socio]]** `.paquete_socio_id` → **[[paquete_socio]]**

| | |
| --- | --- |
| Entidad origen | [[paquete_asignado_socio]] (módulo 14) |
| Entidad destino | [[paquete_socio]] (módulo 14) |
| Columna | `paquete_socio_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "se habilita en" |

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[14_publicidad_campanas]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
