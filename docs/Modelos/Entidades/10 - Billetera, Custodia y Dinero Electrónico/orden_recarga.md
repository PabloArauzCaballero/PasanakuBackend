---
tags:
  - entidad
  - modulo/10-billetera-custodia-y-dinero-electronico
tabla: orden_recarga
clase: OrdenRecarga
modulo: "10 — Billetera, Custodia y Dinero Electrónico"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 21
fk_salientes: 5
fk_entrantes: 1
append_only: false
---

# `orden_recarga`

> Módulo [[10_billetera_custodia|10 — Billetera, Custodia y Dinero Electrónico]] · clase `OrdenRecarga` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `cuenta_billetera_id` | UUID | FK IDX | no | FK, IDX |
| `instrumento_fondeo_id` | UUID | FK | sí | FK, NULL |
| `proveedor_id` | UUID | FK | sí | FK, NULL, M3 |
| `pago_id` | UUID | FK | sí | FK, NULL, M3 |
| `transaccion_id` | UUID | FK | sí | FK, NULL |
| `monto_bruto` | DECIMAL(16,2) | — | no | CK: > 0 |
| `costo_proveedor` | DECIMAL(10,2) | — | no | — |
| `monto_acreditado` | DECIMAL(16,2) | — | no | — |
| `moneda` | CHAR(3) | — | no | — |
| `estado` | VARCHAR(15) | IDX | no | CK, IDX |
| `medio` | VARCHAR(30) | — | sí | NULL |
| `cotizacion_id` | UUID | — | sí | NULL, polimorfica |
| `referencia_externa` | VARCHAR(80) | UQ | sí | NULL |
| `clave_idempotencia` | VARCHAR(100) | — | no | — |
| `solicitada_en` | TIMESTAMPTZ | — | no | — |
| `acreditada_en` | TIMESTAMPTZ | — | sí | NULL |
| `expira_en` | TIMESTAMPTZ | — | sí | NULL |
| `ultima_consulta_en` | TIMESTAMPTZ | — | sí | NULL |
| `qr_contenido` | VARCHAR(512) | — | sí | NULL |
| `qr_origen` | VARCHAR(10) | — | sí | CK, NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ix_orden_recarga_por_preguntar` | INDEX parcial | `expira_en` |
| `uq_recarga_idem` | UNIQUE | `cuenta_billetera_id`, `clave_idempotencia` |
| `uq_recarga_referencia` | UNIQUE | `referencia_externa` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `cuenta_billetera_id` | [[cuenta_billetera]] | 10 | no | [[orden_recarga.cuenta_billetera_id → cuenta_billetera]] |
| `instrumento_fondeo_id` | [[instrumento_fondeo]] | 10 | sí | [[orden_recarga.instrumento_fondeo_id → instrumento_fondeo]] |
| `pago_id` | [[pago]] | ↗ 03 | sí | [[orden_recarga.pago_id → pago]] |
| `proveedor_id` | [[proveedor_pago]] | ↗ 03 | sí | [[orden_recarga.proveedor_id → proveedor_pago]] |
| `transaccion_id` | [[transaccion_billetera]] | 10 | sí | [[orden_recarga.transaccion_id → transaccion_billetera]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[recarga_sin_acreditar]] | `orden_recarga_id` | 10 | [[recarga_sin_acreditar.orden_recarga_id → orden_recarga]] |

## Entidades vecinas

[[cuenta_billetera]] · [[instrumento_fondeo]] · [[pago]] · [[proveedor_pago]] · [[recarga_sin_acreditar]] · [[transaccion_billetera]]

## Ver también

- Justificación de negocio: [[10_billetera_custodia]]
- Diagramas: `docs/entidades/10_billetera_custodia.puml`
- Índice: [[_Entidades]] · [[Index]]
