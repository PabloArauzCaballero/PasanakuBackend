---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
origen: compra_a_aliado
columna: sucursal_socio_id
destino: sucursal_socio
modulo_origen: "14"
modulo_destino: "14"
cross_modulo: false
opcional: true
cardinalidad: "uno a muchos (0..N)"
---

# compra_a_aliado.sucursal_socio_id → sucursal_socio

> **[[compra_a_aliado]]** `.sucursal_socio_id` → **[[sucursal_socio]]**

| | |
| --- | --- |
| Entidad origen | [[compra_a_aliado]] (módulo 14) |
| Entidad destino | [[sucursal_socio]] (módulo 14) |
| Columna | `sucursal_socio_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | no (admite NULL) |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "se retira en" |

> [!note] Opcional
> La columna admite `NULL`: la relación puede no existir. Conviene revisar en la ficha de negocio qué significa su ausencia.

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[14_publicidad_campanas]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
