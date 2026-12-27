---
tags:
  - entidad
  - modulo/05-notificaciones-y-comunicaciones
tabla: propuesta_politica_marketing
clase: PropuestaPoliticaMarketing
modulo: "05 — Notificaciones y Comunicaciones"
clave_primaria: [id]
columnas: 11
fk_salientes: 2
fk_entrantes: 0
append_only: false
---

# `propuesta_politica_marketing`

> Módulo [[05_notificaciones|05 — Notificaciones y Comunicaciones]] · clase `PropuestaPoliticaMarketing`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `descanso_desde` | TIME | — | no | — |
| `descanso_hasta` | TIME | — | no | — |
| `maximo_envios` | SMALLINT | — | no | CK: > 0 |
| `ventana_dias` | SMALLINT | — | no | CK: > 0 |
| `estado` | VARCHAR(12) | IDX | no | CK, IDX |
| `propuesta_por` | UUID | FK | no | FK, M1 |
| `propuesta_en` | TIMESTAMPTZ | — | no | — |
| `revisada_por` | UUID | FK | sí | FK, NULL, M1 |
| `revisada_en` | TIMESTAMPTZ | — | sí | NULL |
| `clave_idempotencia` | UUID | UQ | no | UQ |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_propuesta_politica_cuatro_ojos` | CHECK | `estado`, `propuesta_por`, `revisada_por` |
| `ck_propuesta_politica_descanso` | CHECK | `descanso_desde`, `descanso_hasta` |
| `ck_propuesta_politica_revision` | CHECK | `estado`, `revisada_en`, `revisada_por` |
| `uq_propuesta_politica_pendiente` | UNIQUE parcial | `estado` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `propuesta_por` | [[usuario]] | ↗ 01 | no | [[propuesta_politica_marketing.propuesta_por → usuario]] |
| `revisada_por` | [[usuario]] | ↗ 01 | sí | [[propuesta_politica_marketing.revisada_por → usuario]] |

## Entidades vecinas

[[usuario]]

## Ver también

- Justificación de negocio: [[05_notificaciones]]
- Diagramas: `docs/entidades/05_notificaciones.puml`
- Índice: [[_Entidades]] · [[Index]]
