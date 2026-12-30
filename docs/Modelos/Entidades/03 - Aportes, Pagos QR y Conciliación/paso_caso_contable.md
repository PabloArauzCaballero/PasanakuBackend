---
tags:
  - entidad
  - modulo/03-aportes-pagos-qr-y-conciliacion
tabla: paso_caso_contable
clase: PasoCasoContable
modulo: "03 — Aportes, Pagos QR y Conciliación"
clave_primaria: [id]
columnas: 6
fk_salientes: 2
fk_entrantes: 0
append_only: false
---

# `paso_caso_contable`

> Módulo [[03_aportes_pagos_qr|03 — Aportes, Pagos QR y Conciliación]] · clase `PasoCasoContable`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `caso_contable_id` | UUID | FK IDX | no | FK, IDX |
| `paso` | VARCHAR(10) | — | no | CK: ABIERTO|EXPLICADO|DEVUELTO|CERRADO |
| `hecho_por` | UUID | FK | sí | FK, NULL |
| `nota` | VARCHAR(500) | — | sí | NULL |
| `ocurrido_en` | TIMESTAMPTZ | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `caso_contable_id` | [[caso_contable]] | 03 | no | [[paso_caso_contable.caso_contable_id → caso_contable]] |
| `hecho_por` | [[usuario]] | ↗ 01 | sí | [[paso_caso_contable.hecho_por → usuario]] |

## Entidades vecinas

[[caso_contable]] · [[usuario]]

## Ver también

- Justificación de negocio: [[03_aportes_pagos_qr]]
- Diagramas: `docs/entidades/03_aportes_pagos_qr.puml`
- Índice: [[_Entidades]] · [[Index]]
