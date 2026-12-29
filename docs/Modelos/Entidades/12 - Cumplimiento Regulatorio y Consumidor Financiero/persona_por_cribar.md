---
tags:
  - entidad
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
tabla: persona_por_cribar
clase: PersonaPorCribar
modulo: "12 — Cumplimiento Regulatorio y Consumidor Financiero"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 6
fk_salientes: 0
fk_entrantes: 0
append_only: false
---

# `persona_por_cribar`

> Módulo [[12_cumplimiento_asfi|12 — Cumplimiento Regulatorio y Consumidor Financiero]] · clase `PersonaPorCribar` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `usuario_id` | UUID | IDX | no | IDX |
| `verificacion_id` | UUID | UQ | no | UQ |
| `pedido_en` | TIMESTAMPTZ | — | no | — |
| `cribada_en` | TIMESTAMPTZ | IDX | sí | NULL, IDX |
| `ya_operaba` | BOOLEAN | — | no | — |

## Notas del modelo

> Una fila por verificacion de identidad aprobada: la persona
> espera su cribado. Se anota al llegar el aviso y se resuelve
> aparte, asi una dependencia caida no pierde a nadie.

## Ver también

- Justificación de negocio: [[12_cumplimiento_asfi]]
- Diagramas: `docs/entidades/12_cumplimiento_asfi.puml`
- Índice: [[_Entidades]] · [[Index]]
