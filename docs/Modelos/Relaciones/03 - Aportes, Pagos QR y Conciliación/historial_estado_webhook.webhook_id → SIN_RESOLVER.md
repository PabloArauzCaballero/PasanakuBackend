---
tags:
  - relacion
  - fk
  - modulo/03-aportes-pagos-qr-y-conciliacion
origen: historial_estado_webhook
columna: webhook_id
destino: sin-resolver
modulo_origen: "03"
modulo_destino: "—"
cross_modulo: false
opcional: false
cardinalidad: "no declarada en el diagrama"
---

# historial_estado_webhook.webhook_id → SIN_RESOLVER

> **[[historial_estado_webhook]]** `.webhook_id` → **sin resolver**

| | |
| --- | --- |
| Entidad origen | [[historial_estado_webhook]] (módulo 03) |
| Entidad destino | *sin resolver* |
| Columna | `webhook_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |

## Ver también

- [[03_aportes_pagos_qr]] — justificación de negocio del origen
- [[_Relaciones]] · [[Index]]
