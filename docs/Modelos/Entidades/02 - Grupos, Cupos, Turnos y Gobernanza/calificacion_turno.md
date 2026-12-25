---
tags:
  - entidad
  - modulo/02-grupos-cupos-turnos-y-gobernanza
tabla: calificacion_turno
modulo: "02 — Grupos, Cupos, Turnos y Gobernanza"
clave_primaria: [id]
columnas: 13
fk_salientes: 3
fk_entrantes: 0
append_only: false
---

# `calificacion_turno`

> Módulo [[02_grupos_turnos|02 — Grupos, Cupos, Turnos y Gobernanza]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `grupo_id` | UUID | FK IDX | no | FK, IDX |
| `cupo_id` | UUID | FK | no | FK |
| `participante_id` | UUID | FK | no | FK |
| `orden_asignado` | SMALLINT | — | no | — |
| `tiene_historial` | BOOLEAN | — | no | — |
| `puntaje` | DECIMAL(6,2) | — | sí | NULL |
| `modelo_version` | VARCHAR(20) | — | sí | NULL |
| `calculado_en` | TIMESTAMPTZ | — | sí | NULL |
| `factores` | JSONB | — | no | — |
| `fecha_ingreso` | TIMESTAMPTZ | — | no | — |
| `congelado_en` | TIMESTAMPTZ | — | no | — |
| `correlacion_id` | UUID | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_calificacion_turno_factores` | CHECK | `factores` |
| `ck_calificacion_turno_historial` | CHECK | `calculado_en`, `modelo_version`, `puntaje`, `tiene_historial` |
| `ck_calificacion_turno_orden` | CHECK | `orden_asignado` |
| `ck_calificacion_turno_puntaje` | CHECK | `puntaje` |
| `uq_calificacion_turno_grupo_cupo` | UNIQUE | `grupo_id`, `cupo_id` |
| `uq_calificacion_turno_grupo_orden` | UNIQUE | `grupo_id`, `orden_asignado` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `cupo_id` | [[cupo]] | 02 | no | [[calificacion_turno.cupo_id → cupo]] |
| `grupo_id` | [[grupo]] | 02 | no | [[calificacion_turno.grupo_id → grupo]] |
| `participante_id` | [[participante]] | 02 | no | [[calificacion_turno.participante_id → participante]] |

## Entidades vecinas

[[cupo]] · [[grupo]] · [[participante]]

## Ver también

- Justificación de negocio: [[02_grupos_turnos]]
- Diagramas: `docs/entidades/02_grupos_turnos.puml`
- Índice: [[_Entidades]] · [[Index]]
