---
tags:
  - entidad
  - modulo/03-aportes-pagos-qr-y-conciliacion
tabla: preferencia_pago_automatico
modulo: "03 — Aportes, Pagos QR y Conciliación"
clave_primaria: [id]
columnas: 5
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `preferencia_pago_automatico`

> Módulo [[03_aportes_pagos_qr|03 — Aportes, Pagos QR y Conciliación]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `participante_id` | UUID | FK UQ | no | FK, UQ |
| `activo` | BOOLEAN | — | no | — |
| `actualizado_en` | TIMESTAMPTZ | — | no | — |
| `encendido_por` | UUID | — | sí | NULL |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `participante_id` | [[participante]] | ↗ 02 | no | [[preferencia_pago_automatico.participante_id → participante]] |

## Entidades vecinas

[[participante]]

## Ver también

- Justificación de negocio: [[03_aportes_pagos_qr]]
- Diagramas: `docs/entidades/03_aportes_pagos_qr.puml`
- Índice: [[_Entidades]] · [[Index]]
