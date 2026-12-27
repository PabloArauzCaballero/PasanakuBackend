---
tags:
  - relacion
  - fk
  - modulo/03-aportes-pagos-qr-y-conciliacion
origen: corrida_pago_automatico
columna: inicio_id
destino: sin-resolver
modulo_origen: "03"
modulo_destino: "—"
cross_modulo: false
opcional: true
cardinalidad: "no declarada en el diagrama"
---

# corrida_pago_automatico.inicio_id → SIN_RESOLVER

> **[[corrida_pago_automatico]]** `.inicio_id` → **sin resolver**

| | |
| --- | --- |
| Entidad origen | [[corrida_pago_automatico]] (módulo 03) |
| Entidad destino | *sin resolver* |
| Columna | `inicio_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | no (admite NULL) |
| Uno a uno | no |
| Cruza módulos | no |

> [!note] Opcional
> La columna admite `NULL`: la relación puede no existir. Conviene revisar en la ficha de negocio qué significa su ausencia.

## Ver también

- [[03_aportes_pagos_qr]] — justificación de negocio del origen
- [[_Relaciones]] · [[Index]]
