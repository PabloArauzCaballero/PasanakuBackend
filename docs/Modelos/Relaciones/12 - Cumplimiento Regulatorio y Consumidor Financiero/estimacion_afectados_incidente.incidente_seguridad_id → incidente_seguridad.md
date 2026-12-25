---
tags:
  - relacion
  - fk
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
origen: estimacion_afectados_incidente
columna: incidente_seguridad_id
destino: incidente_seguridad
modulo_origen: "12"
modulo_destino: "12"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# estimacion_afectados_incidente.incidente_seguridad_id → incidente_seguridad

> **[[estimacion_afectados_incidente]]** `.incidente_seguridad_id` → **[[incidente_seguridad]]**

| | |
| --- | --- |
| Entidad origen | [[estimacion_afectados_incidente]] (módulo 12) |
| Entidad destino | [[incidente_seguridad]] (módulo 12) |
| Columna | `incidente_seguridad_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "se reestima con" |

## Ver también

- [[12_cumplimiento_asfi]] — justificación de negocio del origen
- [[12_cumplimiento_asfi]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
