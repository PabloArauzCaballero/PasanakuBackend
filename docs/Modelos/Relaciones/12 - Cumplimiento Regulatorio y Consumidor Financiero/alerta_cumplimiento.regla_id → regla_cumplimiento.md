---
tags:
  - relacion
  - fk
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
origen: alerta_cumplimiento
columna: regla_id
destino: regla_cumplimiento
modulo_origen: "12"
modulo_destino: "12"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# alerta_cumplimiento.regla_id → regla_cumplimiento

> **[[alerta_cumplimiento]]** `.regla_id` → **[[regla_cumplimiento]]**

| | |
| --- | --- |
| Entidad origen | [[alerta_cumplimiento]] (módulo 12) |
| Entidad destino | [[regla_cumplimiento]] (módulo 12) |
| Columna | `regla_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "detecta" |

## Ver también

- [[12_cumplimiento_asfi]] — justificación de negocio del origen
- [[12_cumplimiento_asfi]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
