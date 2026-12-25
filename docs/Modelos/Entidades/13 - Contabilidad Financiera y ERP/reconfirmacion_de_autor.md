---
tags:
  - entidad
  - modulo/13-contabilidad-financiera-y-erp
  - append-only
tabla: reconfirmacion_de_autor
clase: ReconfirmacionDeAutor
modulo: "13 — Contabilidad Financiera y ERP"
clave_primaria: [id]
columnas: 6
fk_salientes: 1
fk_entrantes: 0
append_only: true
---

# `reconfirmacion_de_autor`

> Módulo [[13_contabilidad_erp|13 — Contabilidad Financiera y ERP]] · clase `ReconfirmacionDeAutor` · **append-only** (sin `UPDATE`/`DELETE`)

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `documento_tipo` | VARCHAR(20) | UQ | no | CK, UQ+documento_id |
| `documento_id` | UUID | — | no | — |
| `reconfirmada_por` | UUID | FK IDX | no | FK, IDX |
| `reconfirmada_en` | TIMESTAMPTZ | — | no | — |
| `motivo` | VARCHAR(300) | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `reconfirmada_por` | [[usuario]] | ↗ 01 | no | [[reconfirmacion_de_autor.reconfirmada_por → usuario]] |

## Entidades vecinas

[[usuario]]

## Ver también

- Justificación de negocio: [[13_contabilidad_erp]]
- Diagramas: `docs/entidades/13_contabilidad_erp.puml`
- Índice: [[_Entidades]] · [[Index]]
