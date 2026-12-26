---
tags:
  - entidad
  - modulo/13-contabilidad-financiera-y-erp
  - append-only
tabla: enlace_asiento_documento
modulo: "13 — Contabilidad Financiera y ERP"
clave_primaria: [id]
columnas: 6
fk_salientes: 1
fk_entrantes: 0
append_only: true
---

# `enlace_asiento_documento`

> Módulo [[13_contabilidad_erp|13 — Contabilidad Financiera y ERP]] · **append-only** (sin `UPDATE`/`DELETE`)

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `origen_tipo` | VARCHAR(20) | UQ | no | UQ+origen_id+hecho |
| `origen_id` | UUID | — | no | — |
| `hecho` | VARCHAR(30) | — | no | — |
| `asiento_contable_id` | UUID | FK UQ | no | FK, UQ, M3 |
| `enlazado_en` | TIMESTAMPTZ | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `asiento_contable_id` | [[asiento_contable]] | ↗ 03 | no | [[enlace_asiento_documento.asiento_contable_id → asiento_contable]] |

## Entidades vecinas

[[asiento_contable]]

## Ver también

- Justificación de negocio: [[13_contabilidad_erp]]
- Diagramas: `docs/entidades/13_contabilidad_erp.puml`
- Índice: [[_Entidades]] · [[Index]]
