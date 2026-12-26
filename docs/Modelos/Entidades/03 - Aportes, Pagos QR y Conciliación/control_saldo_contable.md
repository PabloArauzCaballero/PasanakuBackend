---
tags:
  - entidad
  - modulo/03-aportes-pagos-qr-y-conciliacion
tabla: control_saldo_contable
clase: ControlSaldoContable
modulo: "03 — Aportes, Pagos QR y Conciliación"
clave_primaria: [id]
columnas: 5
fk_salientes: 0
fk_entrantes: 0
append_only: false
---

# `control_saldo_contable`

> Módulo [[03_aportes_pagos_qr|03 — Aportes, Pagos QR y Conciliación]] · clase `ControlSaldoContable`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `corrido_en` | TIMESTAMPTZ | IDX | no | IDX |
| `cuentas_revisadas` | INTEGER | — | no | — |
| `cuentas_distintas` | INTEGER | — | no | — |
| `detalle` | JSONB | — | no | — |

## Ver también

- Justificación de negocio: [[03_aportes_pagos_qr]]
- Diagramas: `docs/entidades/03_aportes_pagos_qr.puml`
- Índice: [[_Entidades]] · [[Index]]
