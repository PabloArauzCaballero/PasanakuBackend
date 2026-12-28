---
tags:
  - entidad
  - modulo/13-contabilidad-financiera-y-erp
  - append-only
tabla: archivo_de_factura
clase: ArchivoDeFactura
modulo: "13 — Contabilidad Financiera y ERP"
clave_primaria: [id]
columnas: 8
fk_salientes: 2
fk_entrantes: 0
append_only: true
---

# `archivo_de_factura`

> Módulo [[13_contabilidad_erp|13 — Contabilidad Financiera y ERP]] · clase `ArchivoDeFactura` · **append-only** (sin `UPDATE`/`DELETE`)

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `factura_proveedor_id` | UUID | FK UQ | no | FK, UQ+hash_sha256 |
| `clave_objeto` | VARCHAR(255) | UQ | no | UQ |
| `hash_sha256` | CHAR(64) | — | no | — |
| `tipo_contenido` | VARCHAR(40) | — | no | — |
| `tamano_bytes` | INTEGER | — | no | CK: > 0 |
| `subido_por` | UUID | FK IDX | no | FK, IDX |
| `subido_en` | TIMESTAMPTZ | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `factura_proveedor_id` | [[factura_proveedor]] | 13 | no | [[archivo_de_factura.factura_proveedor_id → factura_proveedor]] |
| `subido_por` | [[usuario]] | ↗ 01 | no | [[archivo_de_factura.subido_por → usuario]] |

## Entidades vecinas

[[factura_proveedor]] · [[usuario]]

## Ver también

- Justificación de negocio: [[13_contabilidad_erp]]
- Diagramas: `docs/entidades/13_contabilidad_erp.puml`
- Índice: [[_Entidades]] · [[Index]]
