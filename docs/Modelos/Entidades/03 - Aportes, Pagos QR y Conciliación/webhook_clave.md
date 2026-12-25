---
tags:
  - entidad
  - modulo/03-aportes-pagos-qr-y-conciliacion
tabla: webhook_clave
modulo: "03 — Aportes, Pagos QR y Conciliación"
clave_primaria: [proveedor_id, clave_idempotencia]
columnas: 4
fk_salientes: 0
fk_entrantes: 0
append_only: false
---

# `webhook_clave`

> Módulo [[03_aportes_pagos_qr|03 — Aportes, Pagos QR y Conciliación]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `proveedor_id` | UUID | PK | no | PK |
| `clave_idempotencia` | VARCHAR(120) | PK | no | PK |
| `webhook_id` | UUID | IDX | no | IDX |
| `recibido_en` | TIMESTAMPTZ | IDX | no | IDX |

## Ver también

- Justificación de negocio: [[03_aportes_pagos_qr]]
- Diagramas: `docs/entidades/03_aportes_pagos_qr.puml`
- Índice: [[_Entidades]] · [[Index]]
