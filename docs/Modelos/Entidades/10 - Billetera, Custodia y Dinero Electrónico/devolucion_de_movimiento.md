---
tags:
  - entidad
  - modulo/10-billetera-custodia-y-dinero-electronico
tabla: devolucion_de_movimiento
modulo: "10 — Billetera, Custodia y Dinero Electrónico"
clave_primaria: [id]
columnas: 8
fk_salientes: 2
fk_entrantes: 0
append_only: false
---

# `devolucion_de_movimiento`

> Módulo [[10_billetera_custodia|10 — Billetera, Custodia y Dinero Electrónico]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `transaccion_original_id` | UUID | FK | no | FK |
| `via` | VARCHAR(15) | — | no | CK |
| `monto` | DECIMAL(14,2) | — | no | CK: >= 0 |
| `moneda` | CHAR(3) | — | no | — |
| `transaccion_id` | UUID | FK UQ | sí | FK, NULL |
| `solicitud_retiro_id` | UUID | — | sí | NULL, polimorfica |
| `creado_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_devolucion_de_movimiento_por_via` | CHECK | `monto`, `solicitud_retiro_id`, `transaccion_id`, `transaccion_original_id`, `via` |
| `ix_devolucion_de_movimiento_original` | INDEX | `transaccion_original_id` |
| `uq_devolucion_de_movimiento_cierre` | UNIQUE parcial | `transaccion_original_id` |
| `uq_devolucion_de_movimiento_transaccion` | UNIQUE | `transaccion_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `transaccion_id` | [[transaccion_billetera]] | 10 | sí | [[devolucion_de_movimiento.transaccion_id → transaccion_billetera]] |
| `transaccion_original_id` | [[transaccion_billetera]] | 10 | no | [[devolucion_de_movimiento.transaccion_original_id → transaccion_billetera]] |

## Entidades vecinas

[[transaccion_billetera]]

## Ver también

- Justificación de negocio: [[10_billetera_custodia]]
- Diagramas: `docs/entidades/10_billetera_custodia.puml`
- Índice: [[_Entidades]] · [[Index]]
