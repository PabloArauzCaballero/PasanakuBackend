---
tags:
  - entidad
  - modulo/03-aportes-pagos-qr-y-conciliacion
tabla: historial_estado_webhook
modulo: "03 — Aportes, Pagos QR y Conciliación"
clave_primaria: [id]
columnas: 7
fk_salientes: 2
fk_entrantes: 0
append_only: false
---

# `historial_estado_webhook`

> Módulo [[03_aportes_pagos_qr|03 — Aportes, Pagos QR y Conciliación]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `webhook_id` | UUID | FK IDX | no | FK, IDX |
| `estado_anterior` | VARCHAR(15) | — | no | — |
| `estado_nuevo` | VARCHAR(15) | — | no | — |
| `error_procesamiento` | TEXT | — | sí | NULL |
| `pago_id` | UUID | FK | sí | FK, NULL |
| `fecha_hora` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `uq_historial_estado_webhook_salida` | UNIQUE | `webhook_id`, `estado_anterior` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `pago_id` | [[pago]] | 03 | sí | [[historial_estado_webhook.pago_id → pago]] |
| `webhook_id` | *sin resolver* | — | no | [[historial_estado_webhook.webhook_id → SIN_RESOLVER]] |

## Entidades vecinas

[[pago]]

## Ver también

- Justificación de negocio: [[03_aportes_pagos_qr]]
- Diagramas: `docs/entidades/03_aportes_pagos_qr.puml`
- Índice: [[_Entidades]] · [[Index]]
