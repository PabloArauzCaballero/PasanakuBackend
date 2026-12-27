---
tags:
  - entidad
  - modulo/03-aportes-pagos-qr-y-conciliacion
tabla: corrida_pago_automatico
clase: CorridaPagoAutomatico
modulo: "03 — Aportes, Pagos QR y Conciliación"
clave_primaria: [id]
columnas: 9
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `corrida_pago_automatico`

> Módulo [[03_aportes_pagos_qr|03 — Aportes, Pagos QR y Conciliación]] · clase `CorridaPagoAutomatico`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `inicio_id` | UUID | FK IDX | sí | FK, NULL, IDX |
| `dia` | DATE | IDX | no | IDX |
| `corrida_en` | TIMESTAMPTZ | — | no | — |
| `terminada` | BOOLEAN | — | no | — |
| `pedidas` | INTEGER | — | no | — |
| `no_corresponde` | INTEGER | — | no | — |
| `sin_datos` | INTEGER | — | no | — |
| `fallidas` | INTEGER | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `inicio_id` | *sin resolver* | — | sí | [[corrida_pago_automatico.inicio_id → SIN_RESOLVER]] |

## Ver también

- Justificación de negocio: [[03_aportes_pagos_qr]]
- Diagramas: `docs/entidades/03_aportes_pagos_qr.puml`
- Índice: [[_Entidades]] · [[Index]]
