---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: compra_a_aliado_operacion
clase: CompraAAliadoOperacion
modulo: "14 — Publicidad y Campañas"
clave_primaria: [id]
columnas: 5
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `compra_a_aliado_operacion`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `CompraAAliadoOperacion`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `compra_a_aliado_id` | UUID | FK IDX | no | FK, IDX |
| `tipo` | VARCHAR(15) | — | no | CK |
| `clave_idempotencia` | VARCHAR(100) | UQ | no | UQ |
| `creada_en` | TIMESTAMPTZ | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `compra_a_aliado_id` | [[compra_a_aliado]] | 14 | no | [[compra_a_aliado_operacion.compra_a_aliado_id → compra_a_aliado]] |

## Entidades vecinas

[[compra_a_aliado]]

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
