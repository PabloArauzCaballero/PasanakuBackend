---
tags:
  - entidad
  - modulo/13-contabilidad-financiera-y-erp
  - append-only
tabla: cuenta_de_proveedor
clase: CuentaDeProveedor
modulo: "13 — Contabilidad Financiera y ERP"
clave_primaria: [id]
columnas: 11
fk_salientes: 2
fk_entrantes: 1
append_only: true
---

# `cuenta_de_proveedor`

> Módulo [[13_contabilidad_erp|13 — Contabilidad Financiera y ERP]] · clase `CuentaDeProveedor` · **append-only** (sin `UPDATE`/`DELETE`)

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `tercero_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `entidad_financiera` | VARCHAR(60) | — | no | — |
| `tipo_cuenta` | VARCHAR(15) | — | no | CK |
| `numero_cuenta_cifrado` | VARCHAR(255) | — | no | — |
| `version_llave` | SMALLINT | — | no | — |
| `numero_enmascarado` | VARCHAR(30) | — | no | — |
| `moneda` | CHAR(3) | — | no | — |
| `motivo` | VARCHAR(300) | — | no | — |
| `propuesta_por` | UUID | FK IDX | no | FK, IDX |
| `propuesta_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_cuenta_de_proveedor_sin_claro` | CHECK | `numero_cuenta_cifrado`, `numero_enmascarado` |
| `ck_cuenta_de_proveedor_version_llave` | CHECK | `version_llave` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `propuesta_por` | [[usuario]] | ↗ 01 | no | [[cuenta_de_proveedor.propuesta_por → usuario]] |
| `tercero_comercial_id` | [[tercero_comercial]] | 13 | no | [[cuenta_de_proveedor.tercero_comercial_id → tercero_comercial]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[resolucion_de_cuenta_de_proveedor]] | `cuenta_de_proveedor_id` | 13 | [[resolucion_de_cuenta_de_proveedor.cuenta_de_proveedor_id → cuenta_de_proveedor]] |

## Entidades vecinas

[[resolucion_de_cuenta_de_proveedor]] · [[tercero_comercial]] · [[usuario]]

## Ver también

- Justificación de negocio: [[13_contabilidad_erp]]
- Diagramas: `docs/entidades/13_contabilidad_erp.puml`
- Índice: [[_Entidades]] · [[Index]]
