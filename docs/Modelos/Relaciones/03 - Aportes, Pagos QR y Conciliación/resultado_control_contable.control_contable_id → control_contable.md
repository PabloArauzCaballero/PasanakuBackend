---
tags:
  - relacion
  - fk
  - modulo/03-aportes-pagos-qr-y-conciliacion
origen: resultado_control_contable
columna: control_contable_id
destino: control_contable
modulo_origen: "03"
modulo_destino: "03"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# resultado_control_contable.control_contable_id → control_contable

> **[[resultado_control_contable]]** `.control_contable_id` → **[[control_contable]]**

| | |
| --- | --- |
| Entidad origen | [[resultado_control_contable]] (módulo 03) |
| Entidad destino | [[control_contable]] (módulo 03) |
| Columna | `control_contable_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "deja" |

## Ver también

- [[03_aportes_pagos_qr]] — justificación de negocio del origen
- [[03_aportes_pagos_qr]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
