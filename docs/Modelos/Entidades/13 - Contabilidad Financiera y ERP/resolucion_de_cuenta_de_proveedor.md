---
tags:
  - entidad
  - modulo/13-contabilidad-financiera-y-erp
  - append-only
tabla: resolucion_de_cuenta_de_proveedor
clase: ResolucionDeCuentaDeProveedor
modulo: "13 — Contabilidad Financiera y ERP"
clave_primaria: [id]
columnas: 6
fk_salientes: 2
fk_entrantes: 0
append_only: true
---

# `resolucion_de_cuenta_de_proveedor`

> Módulo [[13_contabilidad_erp|13 — Contabilidad Financiera y ERP]] · clase `ResolucionDeCuentaDeProveedor` · **append-only** (sin `UPDATE`/`DELETE`)

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `cuenta_de_proveedor_id` | UUID | FK UQ | no | FK, UQ |
| `resultado` | VARCHAR(12) | — | no | CK |
| `resuelta_por` | UUID | FK IDX | no | FK, IDX |
| `resuelta_en` | TIMESTAMPTZ | — | no | — |
| `pagable_desde` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_resolucion_de_cuenta_espera` | CHECK | `pagable_desde`, `resuelta_en`, `resultado` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `cuenta_de_proveedor_id` | [[cuenta_de_proveedor]] | 13 | no | [[resolucion_de_cuenta_de_proveedor.cuenta_de_proveedor_id → cuenta_de_proveedor]] |
| `resuelta_por` | [[usuario]] | ↗ 01 | no | [[resolucion_de_cuenta_de_proveedor.resuelta_por → usuario]] |

## Entidades vecinas

[[cuenta_de_proveedor]] · [[usuario]]

## Ver también

- Justificación de negocio: [[13_contabilidad_erp]]
- Diagramas: `docs/entidades/13_contabilidad_erp.puml`
- Índice: [[_Entidades]] · [[Index]]
