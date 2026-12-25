---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
origen: sucursal_usuario_socio
columna: sucursal_socio_id
destino: sucursal_socio
modulo_origen: "14"
modulo_destino: "14"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# sucursal_usuario_socio.sucursal_socio_id → sucursal_socio

> **[[sucursal_usuario_socio]]** `.sucursal_socio_id` → **[[sucursal_socio]]**

| | |
| --- | --- |
| Entidad origen | [[sucursal_usuario_socio]] (módulo 14) |
| Entidad destino | [[sucursal_socio]] (módulo 14) |
| Columna | `sucursal_socio_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "tiene asignado a" |

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[14_publicidad_campanas]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
