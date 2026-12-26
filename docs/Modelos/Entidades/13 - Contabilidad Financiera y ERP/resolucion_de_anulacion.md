---
tags:
  - entidad
  - modulo/13-contabilidad-financiera-y-erp
  - append-only
tabla: resolucion_de_anulacion
clase: ResolucionDeAnulacion
modulo: "13 — Contabilidad Financiera y ERP"
clave_primaria: [id]
columnas: 5
fk_salientes: 2
fk_entrantes: 0
append_only: true
---

# `resolucion_de_anulacion`

> Módulo [[13_contabilidad_erp|13 — Contabilidad Financiera y ERP]] · clase `ResolucionDeAnulacion` · **append-only** (sin `UPDATE`/`DELETE`)

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `anulacion_de_documento_id` | UUID | FK UQ | no | FK, UQ |
| `resultado` | VARCHAR(12) | — | no | CK |
| `resuelta_por` | UUID | FK IDX | no | FK, IDX |
| `resuelta_en` | TIMESTAMPTZ | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `anulacion_de_documento_id` | [[anulacion_de_documento]] | 13 | no | [[resolucion_de_anulacion.anulacion_de_documento_id → anulacion_de_documento]] |
| `resuelta_por` | [[usuario]] | ↗ 01 | no | [[resolucion_de_anulacion.resuelta_por → usuario]] |

## Entidades vecinas

[[anulacion_de_documento]] · [[usuario]]

## Ver también

- Justificación de negocio: [[13_contabilidad_erp]]
- Diagramas: `docs/entidades/13_contabilidad_erp.puml`
- Índice: [[_Entidades]] · [[Index]]
