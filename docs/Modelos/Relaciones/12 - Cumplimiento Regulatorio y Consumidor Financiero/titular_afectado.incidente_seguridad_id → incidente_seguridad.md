---
tags:
  - relacion
  - fk
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
origen: titular_afectado
columna: incidente_seguridad_id
destino: incidente_seguridad
modulo_origen: "12"
modulo_destino: "12"
cross_modulo: false
opcional: false
cardinalidad: "no declarada en el diagrama"
---

# titular_afectado.incidente_seguridad_id → incidente_seguridad

> **[[titular_afectado]]** `.incidente_seguridad_id` → **[[incidente_seguridad]]**

| | |
| --- | --- |
| Entidad origen | [[titular_afectado]] (módulo 12) |
| Entidad destino | [[incidente_seguridad]] (módulo 12) |
| Columna | `incidente_seguridad_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |

## Ver también

- [[12_cumplimiento_asfi]] — justificación de negocio del origen
- [[12_cumplimiento_asfi]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
