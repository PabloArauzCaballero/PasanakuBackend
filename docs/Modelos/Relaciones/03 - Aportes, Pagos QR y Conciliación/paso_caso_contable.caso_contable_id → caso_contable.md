---
tags:
  - relacion
  - fk
  - modulo/03-aportes-pagos-qr-y-conciliacion
origen: paso_caso_contable
columna: caso_contable_id
destino: caso_contable
modulo_origen: "03"
modulo_destino: "03"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (1..N)"
---

# paso_caso_contable.caso_contable_id → caso_contable

> **[[paso_caso_contable]]** `.caso_contable_id` → **[[caso_contable]]**

| | |
| --- | --- |
| Entidad origen | [[paso_caso_contable]] (módulo 03) |
| Entidad destino | [[caso_contable]] (módulo 03) |
| Columna | `caso_contable_id` — UUID |
| Cardinalidad | uno a muchos (1..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "recorre" |

## Ver también

- [[03_aportes_pagos_qr]] — justificación de negocio del origen
- [[03_aportes_pagos_qr]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
