---
tags:
  - entidad
  - modulo/03-aportes-pagos-qr-y-conciliacion
tabla: resolucion_pago_sin_aplicar
clase: ResolucionPagoSinAplicar
modulo: "03 — Aportes, Pagos QR y Conciliación"
clave_primaria: [id]
columnas: 11
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `resolucion_pago_sin_aplicar`

> Módulo [[03_aportes_pagos_qr|03 — Aportes, Pagos QR y Conciliación]] · clase `ResolucionPagoSinAplicar`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `pago_sin_aplicar_id` | UUID | FK IDX | no | FK, IDX |
| `accion` | VARCHAR(20) | — | no | CK: APLICAR_A_LA_CUOTA|ANULAR |
| `motivo` | VARCHAR(300) | — | no | — |
| `estado` | VARCHAR(10) | IDX | no | CK: PENDIENTE|APROBADA|RECHAZADA, IDX |
| `propuesta_por` | UUID | — | no | — |
| `propuesta_en` | TIMESTAMPTZ | — | no | — |
| `revisada_por` | UUID | — | sí | NULL |
| `revisada_en` | TIMESTAMPTZ | — | sí | NULL |
| `motivo_rechazo` | VARCHAR(300) | — | sí | NULL |
| `clave_idempotencia` | UUID | UQ | no | UQ |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_resolucion_pago_sin_aplicar_cuatro_ojos` | CHECK | `propuesta_por`, `revisada_por` |
| `ck_resolucion_pago_sin_aplicar_rechazo` | CHECK | `estado`, `motivo_rechazo` |
| `ck_resolucion_pago_sin_aplicar_revision` | CHECK | `estado`, `revisada_en`, `revisada_por` |
| `uq_resolucion_pago_sin_aplicar_viva` | UNIQUE parcial | `pago_sin_aplicar_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `pago_sin_aplicar_id` | [[pago_sin_aplicar]] | 03 | no | [[resolucion_pago_sin_aplicar.pago_sin_aplicar_id → pago_sin_aplicar]] |

## Entidades vecinas

[[pago_sin_aplicar]]

## Ver también

- Justificación de negocio: [[03_aportes_pagos_qr]]
- Diagramas: `docs/entidades/03_aportes_pagos_qr.puml`
- Índice: [[_Entidades]] · [[Index]]
