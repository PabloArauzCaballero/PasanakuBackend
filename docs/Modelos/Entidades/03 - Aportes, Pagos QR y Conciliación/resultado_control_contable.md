---
tags:
  - entidad
  - modulo/03-aportes-pagos-qr-y-conciliacion
tabla: resultado_control_contable
clase: ResultadoControlContable
modulo: "03 — Aportes, Pagos QR y Conciliación"
clave_primaria: [id]
columnas: 10
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `resultado_control_contable`

> Módulo [[03_aportes_pagos_qr|03 — Aportes, Pagos QR y Conciliación]] · clase `ResultadoControlContable`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `control_contable_id` | UUID | FK IDX | no | FK, IDX |
| `comparacion` | VARCHAR(12) | — | no | CK: MASA|BILLETERA|CUSTODIA |
| `clave` | VARCHAR(40) | — | no | — |
| `moneda` | CHAR(3) | — | no | — |
| `segun_libro` | DECIMAL(18,2) | — | no | — |
| `segun_origen` | DECIMAL(18,2) | — | sí | NULL |
| `fecha_origen` | DATE | — | sí | NULL |
| `resultado` | VARCHAR(10) | — | no | CK: IGUAL|DISTINTO|SIN_DATO |
| `confirmada` | BOOLEAN | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_resultado_control_contable_coherente` | CHECK | `confirmada`, `resultado`, `segun_libro`, `segun_origen` |
| `uq_resultado_control_contable` | UNIQUE | `control_contable_id`, `comparacion`, `clave`, `moneda` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `control_contable_id` | [[control_contable]] | 03 | no | [[resultado_control_contable.control_contable_id → control_contable]] |

## Entidades vecinas

[[control_contable]]

## Ver también

- Justificación de negocio: [[03_aportes_pagos_qr]]
- Diagramas: `docs/entidades/03_aportes_pagos_qr.puml`
- Índice: [[_Entidades]] · [[Index]]
