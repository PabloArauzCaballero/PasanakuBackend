---
tags:
  - entidad
  - modulo/13-contabilidad-financiera-y-erp
  - append-only
tabla: tope_de_compra
clase: TopeDeCompra
modulo: "13 — Contabilidad Financiera y ERP"
clave_primaria: [id]
columnas: 9
fk_salientes: 1
fk_entrantes: 1
append_only: true
---

# `tope_de_compra`

> Módulo [[13_contabilidad_erp|13 — Contabilidad Financiera y ERP]] · clase `TopeDeCompra` · **append-only** (sin `UPDATE`/`DELETE`)

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `monto` | DECIMAL(14,2) | — | no | CK: > 0 |
| `moneda` | CHAR(3) | — | no | — |
| `vigente_desde` | DATE | — | no | — |
| `provisorio` | BOOLEAN | — | no | def: false |
| `motivo` | VARCHAR(300) | — | no | — |
| `propuesto_por` | UUID | FK | sí | FK, NULL |
| `cancela_a` | UUID | — | sí | NULL |
| `propuesto_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_tope_de_compra_autor` | CHECK | `propuesto_por`, `provisorio` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `propuesto_por` | [[usuario]] | ↗ 01 | sí | [[tope_de_compra.propuesto_por → usuario]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[resolucion_de_tope]] | `tope_de_compra_id` | 13 | [[resolucion_de_tope.tope_de_compra_id → tope_de_compra]] |

## Entidades vecinas

[[resolucion_de_tope]] · [[usuario]]

## Ver también

- Justificación de negocio: [[13_contabilidad_erp]]
- Diagramas: `docs/entidades/13_contabilidad_erp.puml`
- Índice: [[_Entidades]] · [[Index]]
