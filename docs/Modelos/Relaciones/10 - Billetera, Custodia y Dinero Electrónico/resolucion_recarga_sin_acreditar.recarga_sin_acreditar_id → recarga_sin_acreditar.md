---
tags:
  - relacion
  - fk
  - modulo/10-billetera-custodia-y-dinero-electronico
origen: resolucion_recarga_sin_acreditar
columna: recarga_sin_acreditar_id
destino: recarga_sin_acreditar
modulo_origen: "10"
modulo_destino: "10"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# resolucion_recarga_sin_acreditar.recarga_sin_acreditar_id → recarga_sin_acreditar

> **[[resolucion_recarga_sin_acreditar]]** `.recarga_sin_acreditar_id` → **[[recarga_sin_acreditar]]**

| | |
| --- | --- |
| Entidad origen | [[resolucion_recarga_sin_acreditar]] (módulo 10) |
| Entidad destino | [[recarga_sin_acreditar]] (módulo 10) |
| Columna | `recarga_sin_acreditar_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "se resuelve con" |

## Ver también

- [[10_billetera_custodia]] — justificación de negocio del origen
- [[10_billetera_custodia]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
