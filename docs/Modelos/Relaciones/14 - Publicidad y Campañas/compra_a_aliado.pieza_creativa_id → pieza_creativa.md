---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
origen: compra_a_aliado
columna: pieza_creativa_id
destino: pieza_creativa
modulo_origen: "14"
modulo_destino: "14"
cross_modulo: false
opcional: true
cardinalidad: "uno a muchos, origen opcional"
---

# compra_a_aliado.pieza_creativa_id → pieza_creativa

> **[[compra_a_aliado]]** `.pieza_creativa_id` → **[[pieza_creativa]]**

| | |
| --- | --- |
| Entidad origen | [[compra_a_aliado]] (módulo 14) |
| Entidad destino | [[pieza_creativa]] (módulo 14) |
| Columna | `pieza_creativa_id` — UUID |
| Cardinalidad | uno a muchos, origen opcional |
| Obligatoria | no (admite NULL) |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "se ve en" |

> [!note] Opcional
> La columna admite `NULL`: la relación puede no existir. Conviene revisar en la ficha de negocio qué significa su ausencia.

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[14_publicidad_campanas]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
