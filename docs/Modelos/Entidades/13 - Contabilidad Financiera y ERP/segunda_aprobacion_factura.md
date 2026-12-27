---
tags:
  - entidad
  - modulo/13-contabilidad-financiera-y-erp
  - append-only
tabla: segunda_aprobacion_factura
clase: SegundaAprobacionFactura
modulo: "13 — Contabilidad Financiera y ERP"
clave_primaria: [id]
columnas: 4
fk_salientes: 2
fk_entrantes: 0
append_only: true
---

# `segunda_aprobacion_factura`

> Módulo [[13_contabilidad_erp|13 — Contabilidad Financiera y ERP]] · clase `SegundaAprobacionFactura` · **append-only** (sin `UPDATE`/`DELETE`)

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `factura_proveedor_id` | UUID | FK UQ | no | FK, UQ |
| `aprobada_por` | UUID | FK IDX | no | FK, IDX |
| `aprobada_en` | TIMESTAMPTZ | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `aprobada_por` | [[usuario]] | ↗ 01 | no | [[segunda_aprobacion_factura.aprobada_por → usuario]] |
| `factura_proveedor_id` | [[factura_proveedor]] | 13 | no | [[segunda_aprobacion_factura.factura_proveedor_id → factura_proveedor]] |

## Entidades vecinas

[[factura_proveedor]] · [[usuario]]

## Ver también

- Justificación de negocio: [[13_contabilidad_erp]]
- Diagramas: `docs/entidades/13_contabilidad_erp.puml`
- Índice: [[_Entidades]] · [[Index]]
