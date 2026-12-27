---
tags:
  - relacion
  - fk
  - modulo/10-billetera-custodia-y-dinero-electronico
origen: recarga_sin_acreditar
columna: orden_recarga_id
destino: orden_recarga
modulo_origen: "10"
modulo_destino: "10"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# recarga_sin_acreditar.orden_recarga_id → orden_recarga

> **[[recarga_sin_acreditar]]** `.orden_recarga_id` → **[[orden_recarga]]**

| | |
| --- | --- |
| Entidad origen | [[recarga_sin_acreditar]] (módulo 10) |
| Entidad destino | [[orden_recarga]] (módulo 10) |
| Columna | `orden_recarga_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "cobrada sin acreditar" |

## Ver también

- [[10_billetera_custodia]] — justificación de negocio del origen
- [[10_billetera_custodia]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
