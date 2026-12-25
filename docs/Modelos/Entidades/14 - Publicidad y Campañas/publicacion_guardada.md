---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: publicacion_guardada
clase: PublicacionGuardada
modulo: "14 — Publicidad y Campañas"
clave_primaria: [id]
columnas: 5
fk_salientes: 2
fk_entrantes: 0
append_only: false
---

# `publicacion_guardada`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `PublicacionGuardada`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `usuario_id` | UUID | FK IDX | no | FK, IDX |
| `publicacion_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `guardada_en` | TIMESTAMPTZ | — | no | — |
| `quitada_en` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ix_publicacion_guardada_lista` | INDEX parcial | expresión |
| `uq_publicacion_guardada_persona` | UNIQUE | `usuario_id`, `publicacion_comercial_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `publicacion_comercial_id` | [[publicacion_comercial]] | 14 | no | [[publicacion_guardada.publicacion_comercial_id → publicacion_comercial]] |
| `usuario_id` | [[usuario]] | ↗ 01 | no | [[publicacion_guardada.usuario_id → usuario]] |

## Entidades vecinas

[[publicacion_comercial]] · [[usuario]]

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
