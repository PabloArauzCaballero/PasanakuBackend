---
tags:
  - entidad
  - modulo/13-contabilidad-financiera-y-erp
  - append-only
tabla: anulacion_de_documento
clase: AnulacionDeDocumento
modulo: "13 — Contabilidad Financiera y ERP"
clave_primaria: [id]
columnas: 9
fk_salientes: 1
fk_entrantes: 1
append_only: true
---

# `anulacion_de_documento`

> Módulo [[13_contabilidad_erp|13 — Contabilidad Financiera y ERP]] · clase `AnulacionDeDocumento` · **append-only** (sin `UPDATE`/`DELETE`)

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `documento_tipo` | VARCHAR(20) | — | no | CK |
| `documento_id` | UUID | IDX | no | IDX |
| `motivo` | VARCHAR(300) | — | no | — |
| `caso` | VARCHAR(15) | — | sí | CK, NULL |
| `numero_devolucion` | VARCHAR(40) | — | sí | NULL |
| `sin_otra_persona` | BOOLEAN | — | sí | NULL |
| `solicitada_por` | UUID | FK IDX | no | FK, IDX |
| `solicitada_en` | TIMESTAMPTZ | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `solicitada_por` | [[usuario]] | ↗ 01 | no | [[anulacion_de_documento.solicitada_por → usuario]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[resolucion_de_anulacion]] | `anulacion_de_documento_id` | 13 | [[resolucion_de_anulacion.anulacion_de_documento_id → anulacion_de_documento]] |

## Entidades vecinas

[[resolucion_de_anulacion]] · [[usuario]]

## Ver también

- Justificación de negocio: [[13_contabilidad_erp]]
- Diagramas: `docs/entidades/13_contabilidad_erp.puml`
- Índice: [[_Entidades]] · [[Index]]
