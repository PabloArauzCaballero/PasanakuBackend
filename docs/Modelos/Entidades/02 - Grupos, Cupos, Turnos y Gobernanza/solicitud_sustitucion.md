---
tags:
  - entidad
  - modulo/02-grupos-cupos-turnos-y-gobernanza
tabla: solicitud_sustitucion
modulo: "02 — Grupos, Cupos, Turnos y Gobernanza"
clave_primaria: [id]
columnas: 14
fk_salientes: 0
fk_entrantes: 0
append_only: false
---

# `solicitud_sustitucion`

> Módulo [[02_grupos_turnos|02 — Grupos, Cupos, Turnos y Gobernanza]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `grupo_id` | UUID | IDX | no | IDX |
| `saliente_participante_id` | UUID | — | no | — |
| `entrante_participante_id` | UUID | — | no | — |
| `clave_idempotencia` | UUID | UQ | no | UQ |
| `motivo` | VARCHAR(1000) | — | no | — |
| `solicitada_por` | UUID | — | no | — |
| `solicitada_en` | TIMESTAMPTZ | — | no | — |
| `correlacion_id` | UUID | — | no | — |
| `rechazada_por` | UUID | — | sí | NULL |
| `rechazada_en` | TIMESTAMPTZ | — | sí | NULL |
| `motivo_rechazo` | VARCHAR(500) | — | sí | NULL |
| `vence_en` | TIMESTAMPTZ | — | no | — |
| `vencimiento_avisado_en` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_solicitud_sustitucion_distintos` | CHECK | `entrante_participante_id`, `saliente_participante_id` |
| `ck_solicitud_sustitucion_motivo` | CHECK | `motivo` |
| `ck_solicitud_sustitucion_vence` | CHECK | `solicitada_en`, `vence_en` |

## Ver también

- Justificación de negocio: [[02_grupos_turnos]]
- Diagramas: `docs/entidades/02_grupos_turnos.puml`
- Índice: [[_Entidades]] · [[Index]]
