---
tags:
  - entidad
  - modulo/03-aportes-pagos-qr-y-conciliacion
tabla: hecho_contable_recibido
clase: HechoContableRecibido
modulo: "03 — Aportes, Pagos QR y Conciliación"
clave_primaria: [id]
columnas: 15
fk_salientes: 0
fk_entrantes: 0
append_only: false
---

# `hecho_contable_recibido`

> Módulo [[03_aportes_pagos_qr|03 — Aportes, Pagos QR y Conciliación]] · clase `HechoContableRecibido`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `hecho` | VARCHAR(20) | — | no | CK |
| `origen_tipo` | VARCHAR(20) | — | no | CK |
| `origen_id` | UUID | IDX | no | IDX, polimorfica |
| `anulacion_id` | UUID | — | sí | NULL, polimorfica |
| `fecha` | DATE | — | no | — |
| `moneda` | CHAR(3) | — | sí | NULL |
| `conceptos` | JSONB | — | sí | NULL |
| `documento_tipo` | VARCHAR(25) | — | sí | NULL |
| `documento_id` | UUID | — | sí | NULL, polimorfica |
| `cuenta_gasto_id` | UUID | — | sí | NULL, polimorfica |
| `centro_costo_id` | UUID | — | sí | NULL, polimorfica |
| `evento_id` | UUID | — | no | polimorfica |
| `correlacion_id` | UUID | — | no | polimorfica |
| `recibido_en` | TIMESTAMPTZ | IDX | no | IDX |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_hecho_contable_completo` | CHECK | `anulacion_id`, `conceptos`, `moneda` |
| `ck_hecho_contable_origen` | CHECK | `hecho`, `origen_tipo` |
| `uq_hecho_contable_anulado` | UNIQUE parcial | `origen_tipo`, `origen_id` |
| `uq_hecho_contable_original` | UNIQUE parcial | `origen_tipo`, `origen_id` |

## Ver también

- Justificación de negocio: [[03_aportes_pagos_qr]]
- Diagramas: `docs/entidades/03_aportes_pagos_qr.puml`
- Índice: [[_Entidades]] · [[Index]]
