---
tags:
  - relacion
  - fk
  - modulo/10-billetera-custodia-y-dinero-electronico
origen: devolucion_de_movimiento
columna: transaccion_original_id
destino: transaccion_billetera
modulo_origen: "10"
modulo_destino: "10"
cross_modulo: false
opcional: false
cardinalidad: "no declarada en el diagrama"
---

# devolucion_de_movimiento.transaccion_original_id → transaccion_billetera

> **[[devolucion_de_movimiento]]** `.transaccion_original_id` → **[[transaccion_billetera]]**

| | |
| --- | --- |
| Entidad origen | [[devolucion_de_movimiento]] (módulo 10) |
| Entidad destino | [[transaccion_billetera]] (módulo 10) |
| Columna | `transaccion_original_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |

## Ver también

- [[10_billetera_custodia]] — justificación de negocio del origen
- [[10_billetera_custodia]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
