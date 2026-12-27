---
tags:
  - entidad
  - modulo/10-billetera-custodia-y-dinero-electronico
tabla: reparto_del_cierre
modulo: "10 — Billetera, Custodia y Dinero Electrónico"
clave_primaria: [id]
columnas: 14
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `reparto_del_cierre`

> Módulo [[10_billetera_custodia|10 — Billetera, Custodia y Dinero Electrónico]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `grupo_id` | UUID | IDX | no | IDX, polimorfica |
| `tipo` | VARCHAR(20) | — | no | CK |
| `referencia_id` | UUID | — | no | polimorfica |
| `participante_id` | UUID | — | no | polimorfica |
| `usuario_id` | UUID | IDX | no | IDX, polimorfica |
| `orden` | INTEGER | — | no | — |
| `monto` | DECIMAL(14,2) | — | no | CK: > 0 |
| `moneda` | CHAR(3) | — | no | — |
| `estado` | VARCHAR(15) | IDX | no | CK, IDX |
| `motivo_espera` | VARCHAR(40) | — | sí | NULL |
| `transaccion_id` | UUID | FK | sí | FK, NULL |
| `creado_en` | TIMESTAMPTZ | — | no | — |
| `pagado_en` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_reparto_del_cierre_estado` | CHECK | `estado` |
| `ck_reparto_del_cierre_pagado` | CHECK | `estado`, `motivo_espera`, `pagado_en`, `transaccion_id` |
| `uq_reparto_del_cierre_referencia` | UNIQUE | `tipo`, `referencia_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `transaccion_id` | [[transaccion_billetera]] | 10 | sí | [[reparto_del_cierre.transaccion_id → transaccion_billetera]] |

## Entidades vecinas

[[transaccion_billetera]]

## Ver también

- Justificación de negocio: [[10_billetera_custodia]]
- Diagramas: `docs/entidades/10_billetera_custodia.puml`
- Índice: [[_Entidades]] · [[Index]]
