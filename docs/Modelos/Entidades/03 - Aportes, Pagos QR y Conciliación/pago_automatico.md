---
tags:
  - entidad
  - modulo/03-aportes-pagos-qr-y-conciliacion
tabla: pago_automatico
clase: PagoAutomatico
modulo: "03 — Aportes, Pagos QR y Conciliación"
clave_primaria: [id]
columnas: 6
fk_salientes: 0
fk_entrantes: 0
append_only: false
---

# `pago_automatico`

> Módulo [[03_aportes_pagos_qr|03 — Aportes, Pagos QR y Conciliación]] · clase `PagoAutomatico`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `participante_id` | UUID | UQ | no | UQ |
| `usuario_id` | UUID | IDX | no | IDX |
| `activo` | BOOLEAN | — | no | — |
| `activado_en` | TIMESTAMPTZ | — | sí | NULL |
| `actualizado_en` | TIMESTAMPTZ | — | no | — |

## Ver también

- Justificación de negocio: [[03_aportes_pagos_qr]]
- Diagramas: `docs/entidades/03_aportes_pagos_qr.puml`
- Índice: [[_Entidades]] · [[Index]]
