---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
origen: resena_compra
columna: compra_a_aliado_id
destino: compra_a_aliado
modulo_origen: "14"
modulo_destino: "14"
cross_modulo: false
opcional: false
cardinalidad: "uno a uno opcional"
---

# resena_compra.compra_a_aliado_id → compra_a_aliado

> **[[resena_compra]]** `.compra_a_aliado_id` → **[[compra_a_aliado]]**

| | |
| --- | --- |
| Entidad origen | [[resena_compra]] (módulo 14) |
| Entidad destino | [[compra_a_aliado]] (módulo 14) |
| Columna | `compra_a_aliado_id` — UUID |
| Cardinalidad | uno a uno opcional |
| Obligatoria | sí |
| Uno a uno | sí (columna UNIQUE) |
| Cruza módulos | no |
| Semántica | "se califica en" |

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[14_publicidad_campanas]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
