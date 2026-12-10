---
tags:
  - entidad
  - modulo/04-entregas-de-fondo
tabla: pedido_refondeo
modulo: "04 — Entregas de Fondo"
clave_primaria: [id]
columnas: 5
fk_salientes: 2
fk_entrantes: 0
append_only: false
---

# `pedido_refondeo`

> Módulo [[04_entregas_fondo|04 — Entregas de Fondo]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `clave_idempotencia` | VARCHAR(80) | UQ | no | UQ, un refondeo por clave |
| `entrega_id` | UUID | FK IDX | no | FK, IDX |
| `pedido_por` | UUID | FK | no | FK |
| `pedido_en` | TIMESTAMPTZ | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `entrega_id` | [[entrega_fondo]] | 04 | no | [[pedido_refondeo.entrega_id → entrega_fondo]] |
| `pedido_por` | [[usuario]] | ↗ 01 | no | [[pedido_refondeo.pedido_por → usuario]] |

## Entidades vecinas

[[entrega_fondo]] · [[usuario]]

## Ver también

- Justificación de negocio: [[04_entregas_fondo]]
- Diagramas: `docs/entidades/04_entregas_fondo.puml`
- Índice: [[_Entidades]] · [[Index]]
