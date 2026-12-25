---
tags:
  - entidad
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
tabla: registro_en_reporte
clase: RegistroEnReporte
modulo: "12 — Cumplimiento Regulatorio y Consumidor Financiero"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 4
fk_salientes: 2
fk_entrantes: 0
append_only: true
---

# `registro_en_reporte`

> Módulo [[12_cumplimiento_asfi|12 — Cumplimiento Regulatorio y Consumidor Financiero]] · clase `RegistroEnReporte` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `reporte_regulatorio_id` | UUID | FK IDX | no | FK, IDX |
| `registro_operacion_id` | UUID | FK IDX | no | FK, IDX |
| `incluido_en` | TIMESTAMPTZ | — | no | — |

## Notas del modelo

> Que registros entraron en cada reporte, escrito al generarlo.
> Append-only. Lo que nace despues para un mes ya reportado no
> esta en ninguno, y el control lo muestra (R-UIF-24).

## Ver también

- [[reporte_regulatorio]] · [[registro_operacion_relevante]]
- Justificación de negocio: [[12_cumplimiento_asfi]]
- Diagramas: `docs/entidades/12_cumplimiento_asfi.puml`
- Índice: [[_Entidades]] · [[Index]]
