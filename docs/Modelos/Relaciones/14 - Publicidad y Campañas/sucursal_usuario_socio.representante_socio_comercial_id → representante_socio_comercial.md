---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
origen: sucursal_usuario_socio
columna: representante_socio_comercial_id
destino: representante_socio_comercial
modulo_origen: "14"
modulo_destino: "14"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# sucursal_usuario_socio.representante_socio_comercial_id → representante_socio_comercial

> **[[sucursal_usuario_socio]]** `.representante_socio_comercial_id` → **[[representante_socio_comercial]]**

| | |
| --- | --- |
| Entidad origen | [[sucursal_usuario_socio]] (módulo 14) |
| Entidad destino | [[representante_socio_comercial]] (módulo 14) |
| Columna | `representante_socio_comercial_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "trabaja en" |

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[14_publicidad_campanas]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
