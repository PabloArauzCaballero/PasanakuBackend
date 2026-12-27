---
tags:
  - relacion
  - fk
  - modulo/03-aportes-pagos-qr-y-conciliacion
origen: resolucion_pago_sin_aplicar
columna: pago_sin_aplicar_id
destino: pago_sin_aplicar
modulo_origen: "03"
modulo_destino: "03"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# resolucion_pago_sin_aplicar.pago_sin_aplicar_id → pago_sin_aplicar

> **[[resolucion_pago_sin_aplicar]]** `.pago_sin_aplicar_id` → **[[pago_sin_aplicar]]**

| | |
| --- | --- |
| Entidad origen | [[resolucion_pago_sin_aplicar]] (módulo 03) |
| Entidad destino | [[pago_sin_aplicar]] (módulo 03) |
| Columna | `pago_sin_aplicar_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "se resuelve con" |

## Ver también

- [[03_aportes_pagos_qr]] — justificación de negocio del origen
- [[03_aportes_pagos_qr]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
