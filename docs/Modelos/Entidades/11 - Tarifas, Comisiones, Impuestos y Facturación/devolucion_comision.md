---
tags:
  - entidad
  - modulo/11-tarifas-comisiones-impuestos-y-facturacion
tabla: devolucion_comision
clase: DevolucionComision
modulo: "11 — Tarifas, Comisiones, Impuestos y Facturación"
clave_primaria: [id]
columnas: 17
fk_salientes: 6
fk_entrantes: 2
append_only: false
---

# `devolucion_comision`

> Módulo [[11_tarifas_comisiones|11 — Tarifas, Comisiones, Impuestos y Facturación]] · clase `DevolucionComision`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `devengo_id` | UUID | FK IDX | no | FK, IDX |
| `transaccion_id` | UUID | FK | sí | FK, NULL, M10 |
| `reclamo_id` | UUID | FK | sí | FK, NULL, M12 |
| `solicitada_por` | UUID | FK | sí | FK, NULL |
| `autorizada_por` | UUID | FK | sí | FK, NULL |
| `motivo` | VARCHAR(30) | — | no | CK |
| `detalle` | VARCHAR(300) | — | no | — |
| `monto_devuelto` | DECIMAL(12,2) | — | no | CK: > 0 |
| `forma` | VARCHAR(25) | — | no | CK |
| `estado` | VARCHAR(15) | IDX | no | CK, IDX |
| `solicitada_en` | TIMESTAMPTZ | — | no | — |
| `ejecutada_en` | TIMESTAMPTZ | — | sí | NULL |
| `clave_idempotencia` | VARCHAR(100) | — | sí | NULL |
| `rechazada_por` | UUID | FK | sí | FK, NULL |
| `motivo_rechazo` | VARCHAR(300) | — | sí | NULL |
| `rechazada_en` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_devolucion_comision_autorizante` | CHECK | `autorizada_por`, `estado` |
| `ck_devolucion_comision_cuatro_ojos` | CHECK | `autorizada_por`, `solicitada_por` |
| `ck_devolucion_comision_rechazo` | CHECK | `autorizada_por`, `estado`, `motivo_rechazo`, `rechazada_en`, `rechazada_por` |
| `uq_devolucion_comision_clave` | UNIQUE | `devengo_id`, `clave_idempotencia` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `autorizada_por` | [[usuario]] | ↗ 01 | sí | [[devolucion_comision.autorizada_por → usuario]] |
| `devengo_id` | [[devengo_comision]] | 11 | no | [[devolucion_comision.devengo_id → devengo_comision]] |
| `rechazada_por` | [[usuario]] | ↗ 01 | sí | [[devolucion_comision.rechazada_por → usuario]] |
| `reclamo_id` | [[reclamo_cliente]] | ↗ 12 | sí | [[devolucion_comision.reclamo_id → reclamo_cliente]] |
| `solicitada_por` | [[usuario]] | ↗ 01 | sí | [[devolucion_comision.solicitada_por → usuario]] |
| `transaccion_id` | [[transaccion_billetera]] | ↗ 10 | sí | [[devolucion_comision.transaccion_id → transaccion_billetera]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[nota_credito_debito]] | `devolucion_comision_id` | 11 | [[nota_credito_debito.devolucion_comision_id → devolucion_comision]] |
| [[reclamo_cliente]] | `devolucion_comision_id` | ↗ 12 | [[reclamo_cliente.devolucion_comision_id → devolucion_comision]] |

## Entidades vecinas

[[devengo_comision]] · [[nota_credito_debito]] · [[reclamo_cliente]] · [[transaccion_billetera]] · [[usuario]]

## Ver también

- Justificación de negocio: [[11_tarifas_comisiones]]
- Diagramas: `docs/entidades/11_tarifas_comisiones.puml`
- Índice: [[_Entidades]] · [[Index]]
