---
tags:
  - entidad
  - modulo/03-aportes-pagos-qr-y-conciliacion
tabla: control_contable
clase: ControlContable
modulo: "03 — Aportes, Pagos QR y Conciliación"
clave_primaria: [id]
columnas: 5
fk_salientes: 0
fk_entrantes: 2
append_only: false
---

# `control_contable`

> Módulo [[03_aportes_pagos_qr|03 — Aportes, Pagos QR y Conciliación]] · clase `ControlContable`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `corrido_en` | TIMESTAMPTZ | IDX | no | IDX |
| `comparaciones` | INTEGER | — | no | — |
| `distintas` | INTEGER | — | no | — |
| `sin_dato` | INTEGER | — | no | — |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[caso_contable]] | `control_contable_id` | 03 | [[caso_contable.control_contable_id → control_contable]] |
| [[resultado_control_contable]] | `control_contable_id` | 03 | [[resultado_control_contable.control_contable_id → control_contable]] |

## Entidades vecinas

[[caso_contable]] · [[resultado_control_contable]]

## Ver también

- Justificación de negocio: [[03_aportes_pagos_qr]]
- Diagramas: `docs/entidades/03_aportes_pagos_qr.puml`
- Índice: [[_Entidades]] · [[Index]]
