---
tags:
  - entidad
  - modulo/10-billetera-custodia-y-dinero-electronico
tabla: estado_cuenta_billetera
clase: EstadoCuentaBilletera
modulo: "10 — Billetera, Custodia y Dinero Electrónico"
clave_primaria: [id]
columnas: 19
fk_salientes: 2
fk_entrantes: 0
append_only: false
---

# `estado_cuenta_billetera`

> Módulo [[10_billetera_custodia|10 — Billetera, Custodia y Dinero Electrónico]] · clase `EstadoCuentaBilletera`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `cuenta_billetera_id` | UUID | FK IDX | no | FK, IDX |
| `solicitado_por` | UUID | FK | sí | FK, NULL |
| `periodo_desde` | DATE | — | no | — |
| `periodo_hasta` | DATE | — | no | — |
| `moneda` | CHAR(3) | — | sí | NULL |
| `formato` | VARCHAR(3) | — | sí | CK, NULL |
| `huella_codigo` | VARCHAR(64) | UQ | sí | UQ, NULL |
| `motivo_tercero` | VARCHAR(25) | — | sí | CK, NULL |
| `titular_nombre` | VARCHAR(161) | — | sí | NULL |
| `saldo_inicial` | DECIMAL(16,2) | — | no | — |
| `total_creditos` | DECIMAL(16,2) | — | no | — |
| `total_debitos` | DECIMAL(16,2) | — | no | — |
| `saldo_final` | DECIMAL(16,2) | — | no | — |
| `cantidad_movimientos` | INTEGER | — | no | — |
| `url_archivo` | VARCHAR(255) | — | sí | NULL |
| `hash_archivo` | VARCHAR(64) | — | no | — |
| `emitido_en` | TIMESTAMPTZ | — | no | — |
| `entregado_en` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_extracto_cuadra` | CHECK | `saldo_final`, `saldo_inicial`, `total_creditos`, `total_debitos` |
| `ck_extracto_emision_completa` | CHECK | `entregado_en`, `formato`, `huella_codigo`, `moneda`, `motivo_tercero`, `periodo_desde`, `periodo_hasta`, `solicitado_por`, `titular_nombre`, `url_archivo` |
| `ck_extracto_hash` | CHECK | `hash_archivo` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `cuenta_billetera_id` | [[cuenta_billetera]] | 10 | no | [[estado_cuenta_billetera.cuenta_billetera_id → cuenta_billetera]] |
| `solicitado_por` | [[usuario]] | ↗ 01 | sí | [[estado_cuenta_billetera.solicitado_por → usuario]] |

## Entidades vecinas

[[cuenta_billetera]] · [[usuario]]

## Ver también

- Justificación de negocio: [[10_billetera_custodia]]
- Diagramas: `docs/entidades/10_billetera_custodia.puml`
- Índice: [[_Entidades]] · [[Index]]
