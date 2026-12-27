---
tags:
  - entidad
  - modulo/13-contabilidad-financiera-y-erp
  - append-only
tabla: resolucion_de_tope
clase: ResolucionDeTope
modulo: "13 — Contabilidad Financiera y ERP"
clave_primaria: [id]
columnas: 5
fk_salientes: 2
fk_entrantes: 0
append_only: true
---

# `resolucion_de_tope`

> Módulo [[13_contabilidad_erp|13 — Contabilidad Financiera y ERP]] · clase `ResolucionDeTope` · **append-only** (sin `UPDATE`/`DELETE`)

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `tope_de_compra_id` | UUID | FK UQ | no | FK, UQ |
| `resultado` | VARCHAR(12) | — | no | CK |
| `resuelto_por` | UUID | FK IDX | no | FK, IDX |
| `resuelto_en` | TIMESTAMPTZ | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `resuelto_por` | [[usuario]] | ↗ 01 | no | [[resolucion_de_tope.resuelto_por → usuario]] |
| `tope_de_compra_id` | [[tope_de_compra]] | 13 | no | [[resolucion_de_tope.tope_de_compra_id → tope_de_compra]] |

## Entidades vecinas

[[tope_de_compra]] · [[usuario]]

## Ver también

- Justificación de negocio: [[13_contabilidad_erp]]
- Diagramas: `docs/entidades/13_contabilidad_erp.puml`
- Índice: [[_Entidades]] · [[Index]]
