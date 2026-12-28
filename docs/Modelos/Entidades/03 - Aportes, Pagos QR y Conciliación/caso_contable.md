---
tags:
  - entidad
  - modulo/03-aportes-pagos-qr-y-conciliacion
tabla: caso_contable
clase: CasoContable
modulo: "03 — Aportes, Pagos QR y Conciliación"
clave_primaria: [id]
columnas: 15
fk_salientes: 4
fk_entrantes: 1
append_only: false
---

# `caso_contable`

> Módulo [[03_aportes_pagos_qr|03 — Aportes, Pagos QR y Conciliación]] · clase `CasoContable`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `control_contable_id` | UUID | FK IDX | no | FK, IDX |
| `comparacion` | VARCHAR(12) | — | no | CK: MASA|BILLETERA|CUSTODIA |
| `clave` | VARCHAR(40) | — | no | — |
| `moneda` | CHAR(3) | — | no | — |
| `diferencia_al_abrir` | DECIMAL(18,2) | — | no | — |
| `estado` | VARCHAR(10) | IDX | no | CK: ABIERTO|EXPLICADO|CERRADO, IDX |
| `abierto_en` | TIMESTAMPTZ | — | no | — |
| `explicado_por` | UUID | FK | sí | FK, NULL |
| `explicado_en` | TIMESTAMPTZ | — | sí | NULL |
| `explicacion` | VARCHAR(500) | — | sí | NULL |
| `devuelto_por` | UUID | FK | sí | FK, NULL |
| `motivo_devolucion` | VARCHAR(500) | — | sí | NULL |
| `cerrado_por` | UUID | FK | sí | FK, NULL |
| `cerrado_en` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_caso_contable_cerrado` | CHECK | `cerrado_en`, `cerrado_por`, `estado`, `explicado_por` |
| `ck_caso_contable_devuelto` | CHECK | `devuelto_por`, `estado`, `motivo_devolucion` |
| `ck_caso_contable_explicado` | CHECK | `estado`, `explicacion`, `explicado_en`, `explicado_por` |
| `uq_caso_contable_sin_cerrar` | UNIQUE parcial | `comparacion`, `clave`, `moneda` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `cerrado_por` | [[usuario]] | ↗ 01 | sí | [[caso_contable.cerrado_por → usuario]] |
| `control_contable_id` | [[control_contable]] | 03 | no | [[caso_contable.control_contable_id → control_contable]] |
| `devuelto_por` | [[usuario]] | ↗ 01 | sí | [[caso_contable.devuelto_por → usuario]] |
| `explicado_por` | [[usuario]] | ↗ 01 | sí | [[caso_contable.explicado_por → usuario]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[paso_caso_contable]] | `caso_contable_id` | 03 | [[paso_caso_contable.caso_contable_id → caso_contable]] |

## Entidades vecinas

[[control_contable]] · [[paso_caso_contable]] · [[usuario]]

## Ver también

- Justificación de negocio: [[03_aportes_pagos_qr]]
- Diagramas: `docs/entidades/03_aportes_pagos_qr.puml`
- Índice: [[_Entidades]] · [[Index]]
