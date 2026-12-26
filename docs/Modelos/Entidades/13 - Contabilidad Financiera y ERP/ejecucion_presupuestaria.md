---
tags:
  - entidad
  - modulo/13-contabilidad-financiera-y-erp
  - append-only
tabla: ejecucion_presupuestaria
clase: EjecucionPresupuestaria
modulo: "13 — Contabilidad Financiera y ERP"
clave_primaria: [id]
columnas: 7
fk_salientes: 2
fk_entrantes: 0
append_only: true
---

# `ejecucion_presupuestaria`

> Módulo [[13_contabilidad_erp|13 — Contabilidad Financiera y ERP]] · clase `EjecucionPresupuestaria` · **append-only** (sin `UPDATE`/`DELETE`)

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `factura_proveedor_id` | UUID | FK IDX | no | FK, IDX |
| `partida_presupuestaria_id` | UUID | FK IDX | no | FK, IDX |
| `movimiento` | VARCHAR(12) | UQ | no | CK, UQ+factura_proveedor_id+partida_presupuestaria_id |
| `monto` | DECIMAL(14,2) | — | no | CK: > 0 |
| `moneda` | CHAR(3) | — | no | — |
| `registrada_en` | TIMESTAMPTZ | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `factura_proveedor_id` | [[factura_proveedor]] | 13 | no | [[ejecucion_presupuestaria.factura_proveedor_id → factura_proveedor]] |
| `partida_presupuestaria_id` | [[partida_presupuestaria]] | 13 | no | [[ejecucion_presupuestaria.partida_presupuestaria_id → partida_presupuestaria]] |

## Entidades vecinas

[[factura_proveedor]] · [[partida_presupuestaria]]

## Ver también

- Justificación de negocio: [[13_contabilidad_erp]]
- Diagramas: `docs/entidades/13_contabilidad_erp.puml`
- Índice: [[_Entidades]] · [[Index]]
