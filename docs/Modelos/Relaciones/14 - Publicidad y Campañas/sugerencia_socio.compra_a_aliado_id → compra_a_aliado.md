---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
origen: sugerencia_socio
columna: compra_a_aliado_id
destino: compra_a_aliado
modulo_origen: "14"
modulo_destino: "14"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# sugerencia_socio.compra_a_aliado_id → compra_a_aliado

> **[[sugerencia_socio]]** `.compra_a_aliado_id` → **[[compra_a_aliado]]**

| | |
| --- | --- |
| Entidad origen | [[sugerencia_socio]] (módulo 14) |
| Entidad destino | [[compra_a_aliado]] (módulo 14) |
| Columna | `compra_a_aliado_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "habilita" |

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[14_publicidad_campanas]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
