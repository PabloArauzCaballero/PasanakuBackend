---
tags:
  - entidad
  - modulo/03-aportes-pagos-qr-y-conciliacion
tabla: pago_sin_aplicar
clase: PagoSinAplicar
modulo: "03 — Aportes, Pagos QR y Conciliación"
clave_primaria: [id]
columnas: 14
fk_salientes: 4
fk_entrantes: 1
append_only: false
---

# `pago_sin_aplicar`

> Módulo [[03_aportes_pagos_qr|03 — Aportes, Pagos QR y Conciliación]] · clase `PagoSinAplicar`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `webhook_id` | UUID | UQ | no | UQ, un aviso de la pasarela deja a lo sumo un pago sin aplicar |
| `proveedor_id` | UUID | FK IDX | no | FK, IDX |
| `orden_cobro_id` | UUID | FK IDX | sí | FK, IDX, NULL |
| `obligacion_id` | UUID | FK IDX | sí | FK, IDX, NULL |
| `usuario_pagador_id` | UUID | — | sí | NULL |
| `referencia_proveedor` | VARCHAR(120) | — | sí | NULL |
| `monto` | DECIMAL(14,2) | — | sí | NULL |
| `moneda` | CHAR(3) | — | sí | NULL |
| `motivo` | VARCHAR(25) | — | no | CK: ORDEN_INEXISTENTE|SIN_PAGADOR|IMPORTE_ILEGIBLE|IMPORTE_DISTINTO|ORDEN_YA_PAGADA|CUOTA_CERRADA|PAGO_EN_PROCESO |
| `estado` | VARCHAR(10) | IDX | no | CK: PENDIENTE|APLICADO|ANULADO, IDX |
| `pago_id` | UUID | FK UQ | sí | FK, NULL |
| `recibido_en` | TIMESTAMPTZ | — | no | — |
| `resuelto_en` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_pago_sin_aplicar_cierre` | CHECK | `estado`, `pago_id`, `resuelto_en` |
| `ck_pago_sin_aplicar_importe` | CHECK | `moneda`, `monto`, `motivo` |
| `ck_pago_sin_aplicar_orden` | CHECK | `motivo`, `orden_cobro_id` |
| `uq_pago_sin_aplicar_pago` | UNIQUE | `pago_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `obligacion_id` | [[obligacion_aporte]] | 03 | sí | [[pago_sin_aplicar.obligacion_id → obligacion_aporte]] |
| `orden_cobro_id` | [[orden_cobro]] | 03 | sí | [[pago_sin_aplicar.orden_cobro_id → orden_cobro]] |
| `pago_id` | [[pago]] | 03 | sí | [[pago_sin_aplicar.pago_id → pago]] |
| `proveedor_id` | [[proveedor_pago]] | 03 | no | [[pago_sin_aplicar.proveedor_id → proveedor_pago]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[resolucion_pago_sin_aplicar]] | `pago_sin_aplicar_id` | 03 | [[resolucion_pago_sin_aplicar.pago_sin_aplicar_id → pago_sin_aplicar]] |

## Entidades vecinas

[[obligacion_aporte]] · [[orden_cobro]] · [[pago]] · [[proveedor_pago]] · [[resolucion_pago_sin_aplicar]]

## Ver también

- Justificación de negocio: [[03_aportes_pagos_qr]]
- Diagramas: `docs/entidades/03_aportes_pagos_qr.puml`
- Índice: [[_Entidades]] · [[Index]]
