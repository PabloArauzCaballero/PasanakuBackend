---
tags:
  - entidad
  - modulo/10-billetera-custodia-y-dinero-electronico
tabla: recarga_sin_acreditar
modulo: "10 — Billetera, Custodia y Dinero Electrónico"
clave_primaria: [id]
columnas: 13
fk_salientes: 4
fk_entrantes: 1
append_only: false
---

# `recarga_sin_acreditar`

> Módulo [[10_billetera_custodia|10 — Billetera, Custodia y Dinero Electrónico]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `orden_recarga_id` | UUID | FK IDX | no | FK, IDX |
| `cuenta_billetera_id` | UUID | FK IDX | no | FK, IDX |
| `transaccion_proveedor` | VARCHAR(80) | UQ | no | UQ, un cobro del banco deja a lo sumo una fila |
| `monto` | DECIMAL(16,2) | — | no | CK: > 0 |
| `moneda` | CHAR(3) | — | no | — |
| `motivo` | VARCHAR(25) | — | no | CK: IMPORTE_DISTINTO|LIMITE_SUPERADO|BILLETERA_NO_OPERATIVA|ORDEN_CERRADA|SEGUNDO_PAGO|SIN_CUENTA_CONTABLE |
| `estado` | VARCHAR(10) | IDX | no | CK: PENDIENTE|ACREDITADA|ANULADA, IDX |
| `asiento_contable_id` | UUID | FK | sí | FK, NULL |
| `transaccion_id` | UUID | FK UQ | sí | FK, NULL |
| `pagada_en` | TIMESTAMPTZ | — | no | — |
| `recibida_en` | TIMESTAMPTZ | — | no | — |
| `resuelta_en` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_recarga_sin_acreditar_cierre` | CHECK | `estado`, `resuelta_en`, `transaccion_id` |
| `uq_recarga_sin_acreditar_transaccion` | UNIQUE | `transaccion_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `asiento_contable_id` | [[asiento_contable]] | ↗ 03 | sí | [[recarga_sin_acreditar.asiento_contable_id → asiento_contable]] |
| `cuenta_billetera_id` | [[cuenta_billetera]] | 10 | no | [[recarga_sin_acreditar.cuenta_billetera_id → cuenta_billetera]] |
| `orden_recarga_id` | [[orden_recarga]] | 10 | no | [[recarga_sin_acreditar.orden_recarga_id → orden_recarga]] |
| `transaccion_id` | [[transaccion_billetera]] | 10 | sí | [[recarga_sin_acreditar.transaccion_id → transaccion_billetera]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[resolucion_recarga_sin_acreditar]] | `recarga_sin_acreditar_id` | 10 | [[resolucion_recarga_sin_acreditar.recarga_sin_acreditar_id → recarga_sin_acreditar]] |

## Entidades vecinas

[[asiento_contable]] · [[cuenta_billetera]] · [[orden_recarga]] · [[resolucion_recarga_sin_acreditar]] · [[transaccion_billetera]]

## Ver también

- Justificación de negocio: [[10_billetera_custodia]]
- Diagramas: `docs/entidades/10_billetera_custodia.puml`
- Índice: [[_Entidades]] · [[Index]]
