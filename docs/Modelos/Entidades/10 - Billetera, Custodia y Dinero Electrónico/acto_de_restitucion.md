---
tags:
  - entidad
  - modulo/10-billetera-custodia-y-dinero-electronico
tabla: acto_de_restitucion
clase: ActoDeRestitucion
modulo: "10 — Billetera, Custodia y Dinero Electrónico"
clave_primaria: [id]
columnas: 18
fk_salientes: 5
fk_entrantes: 2
append_only: false
---

# `acto_de_restitucion`

> Módulo [[10_billetera_custodia|10 — Billetera, Custodia y Dinero Electrónico]] · clase `ActoDeRestitucion`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `reverso_transaccion_id` | UUID | FK IDX | no | FK, IDX |
| `tipo` | VARCHAR(12) | — | no | CK: RECUPERADA | ACUERDO | PAGO | ASUMIDA | CORRECCION |
| `monto` | NUMERIC(16,2) | — | no | — |
| `moneda` | CHAR(3) | — | no | — |
| `motivo` | VARCHAR(300) | — | no | — |
| `comprobante` | VARCHAR(80) | — | no | — |
| `recibido_en` | DATE | — | sí | NULL |
| `tolerancia_dias` | SMALLINT | — | sí | NULL |
| `corrige_id` | UUID | FK IDX | sí | FK, NULL, IDX |
| `clave_idempotencia` | VARCHAR(100) | UQ | no | UQ |
| `estado` | VARCHAR(12) | — | no | CK: SOLICITADO | AUTORIZADO | RECHAZADO |
| `solicitado_por` | UUID | FK | no | FK |
| `solicitado_en` | TIMESTAMPTZ | — | no | — |
| `resuelto_por` | UUID | FK | sí | FK, NULL |
| `resuelto_en` | TIMESTAMPTZ | — | sí | NULL |
| `motivo_rechazo` | VARCHAR(300) | — | sí | NULL |
| `asiento_id` | UUID | FK | sí | FK, NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_acto_restitucion_asiento` | CHECK | `asiento_id`, `estado`, `tipo` |
| `ck_acto_restitucion_cuatro_ojos` | CHECK | `estado`, `resuelto_por`, `solicitado_por` |
| `ck_acto_restitucion_fin` | CHECK | `estado`, `motivo_rechazo`, `resuelto_en` |
| `ck_acto_restitucion_forma` | CHECK | `corrige_id`, `recibido_en`, `tipo`, `tolerancia_dias` |
| `ck_acto_restitucion_monto` | CHECK | `monto` |
| `uq_acto_restitucion_vivo` | UNIQUE parcial | `reverso_transaccion_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `asiento_id` | [[asiento_contable]] | ↗ 03 | sí | [[acto_de_restitucion.asiento_id → asiento_contable]] |
| `corrige_id` | [[acto_de_restitucion]] | 10 | sí | [[acto_de_restitucion.corrige_id → acto_de_restitucion]] |
| `resuelto_por` | [[usuario]] | ↗ 01 | sí | [[acto_de_restitucion.resuelto_por → usuario]] |
| `reverso_transaccion_id` | [[reverso_transaccion]] | 10 | no | [[acto_de_restitucion.reverso_transaccion_id → reverso_transaccion]] |
| `solicitado_por` | [[usuario]] | ↗ 01 | no | [[acto_de_restitucion.solicitado_por → usuario]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[acto_de_restitucion]] | `corrige_id` | 10 | [[acto_de_restitucion.corrige_id → acto_de_restitucion]] |
| [[cuota_de_restitucion]] | `acto_id` | 10 | [[cuota_de_restitucion.acto_id → acto_de_restitucion]] |

## Entidades vecinas

[[acto_de_restitucion]] · [[asiento_contable]] · [[cuota_de_restitucion]] · [[reverso_transaccion]] · [[usuario]]

## Ver también

- Justificación de negocio: [[10_billetera_custodia]]
- Diagramas: `docs/entidades/10_billetera_custodia.puml`
- Índice: [[_Entidades]] · [[Index]]
