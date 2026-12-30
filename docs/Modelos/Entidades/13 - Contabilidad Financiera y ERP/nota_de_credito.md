---
tags:
  - entidad
  - modulo/13-contabilidad-financiera-y-erp
  - append-only
tabla: nota_de_credito
clase: NotaDeCredito
modulo: "13 — Contabilidad Financiera y ERP"
clave_primaria: [id]
columnas: 5
fk_salientes: 1
fk_entrantes: 0
append_only: true
---

# `nota_de_credito`

> Módulo [[13_contabilidad_erp|13 — Contabilidad Financiera y ERP]] · clase `NotaDeCredito` · **append-only** (sin `UPDATE`/`DELETE`)

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK, polimorfica |
| `cuenta_por_cobrar_id` | UUID | FK IDX | no | FK, IDX |
| `monto` | DECIMAL(14,2) | — | no | CK: > 0 |
| `moneda` | CHAR(3) | — | no | — |
| `emitida_en` | TIMESTAMPTZ | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `cuenta_por_cobrar_id` | [[cuenta_por_cobrar]] | 13 | no | [[nota_de_credito.cuenta_por_cobrar_id → cuenta_por_cobrar]] |

## Entidades vecinas

[[cuenta_por_cobrar]]

## Ver también

- Justificación de negocio: [[13_contabilidad_erp]]
- Diagramas: `docs/entidades/13_contabilidad_erp.puml`
- Índice: [[_Entidades]] · [[Index]]
