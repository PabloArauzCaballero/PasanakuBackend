---
tags:
  - entidad
  - modulo/13-contabilidad-financiera-y-erp
  - append-only
tabla: aprobacion_factura_proveedor
modulo: "13 — Contabilidad Financiera y ERP"
clave_primaria: [id]
columnas: 5
fk_salientes: 2
fk_entrantes: 0
append_only: true
---

# `aprobacion_factura_proveedor`

> Módulo [[13_contabilidad_erp|13 — Contabilidad Financiera y ERP]] · **append-only** (sin `UPDATE`/`DELETE`)

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `factura_proveedor_id` | UUID | FK UQ | no | FK, UQ |
| `aprobada_por` | UUID | FK IDX | no | FK, IDX |
| `aprobada_en` | TIMESTAMPTZ | — | no | — |
| `exige_segunda` | BOOLEAN | — | sí | NULL |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `aprobada_por` | [[usuario]] | ↗ 01 | no | [[aprobacion_factura_proveedor.aprobada_por → usuario]] |
| `factura_proveedor_id` | [[factura_proveedor]] | 13 | no | [[aprobacion_factura_proveedor.factura_proveedor_id → factura_proveedor]] |

## Entidades vecinas

[[factura_proveedor]] · [[usuario]]

## Ver también

- Justificación de negocio: [[13_contabilidad_erp]]
- Diagramas: `docs/entidades/13_contabilidad_erp.puml`
- Índice: [[_Entidades]] · [[Index]]
