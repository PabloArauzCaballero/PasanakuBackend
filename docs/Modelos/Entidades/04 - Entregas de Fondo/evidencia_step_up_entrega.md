---
tags:
  - entidad
  - modulo/04-entregas-de-fondo
tabla: evidencia_step_up_entrega
modulo: "04 — Entregas de Fondo"
clave_primaria: [id]
columnas: 7
fk_salientes: 2
fk_entrantes: 0
append_only: false
---

# `evidencia_step_up_entrega`

> Módulo [[04_entregas_fondo|04 — Entregas de Fondo]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `jti` | UUID | UQ | no | UQ, la evidencia step-up de un acto de entregas se usa una sola vez |
| `usuario_id` | UUID | FK IDX | no | FK, IDX |
| `entrega_id` | UUID | FK IDX | no | FK, IDX |
| `acto` | VARCHAR(20) | — | no | CK: AUTORIZAR_ENTREGA|EMITIR_DESEMBOLSO|ANULAR_DESEMBOLSO |
| `consumida_en` | TIMESTAMPTZ | — | no | — |
| `vence_en` | TIMESTAMPTZ | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `entrega_id` | [[entrega_fondo]] | 04 | no | [[evidencia_step_up_entrega.entrega_id → entrega_fondo]] |
| `usuario_id` | [[usuario]] | ↗ 01 | no | [[evidencia_step_up_entrega.usuario_id → usuario]] |

## Entidades vecinas

[[entrega_fondo]] · [[usuario]]

## Ver también

- Justificación de negocio: [[04_entregas_fondo]]
- Diagramas: `docs/entidades/04_entregas_fondo.puml`
- Índice: [[_Entidades]] · [[Index]]
