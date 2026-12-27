---
tags:
  - entidad
  - modulo/01-identidad-usuarios-y-seguridad
tabla: par_incompatible
modulo: "01 — Identidad, Usuarios y Seguridad"
clave_primaria: [id]
columnas: 4
fk_salientes: 2
fk_entrantes: 0
append_only: false
---

# `par_incompatible`

> Módulo [[01_identidad_usuarios|01 — Identidad, Usuarios y Seguridad]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `permiso_a_id` | UUID | FK | no | FK |
| `permiso_b_id` | UUID | FK UQ | no | FK, UQ+permiso_a_id |
| `motivo` | VARCHAR(160) | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_par_incompatible_orden` | CHECK | `permiso_a_id`, `permiso_b_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `permiso_a_id` | *sin resolver* | — | no | [[par_incompatible.permiso_a_id → SIN_RESOLVER]] |
| `permiso_b_id` | *sin resolver* | — | no | [[par_incompatible.permiso_b_id → SIN_RESOLVER]] |

## Ver también

- Justificación de negocio: [[01_identidad_usuarios]]
- Diagramas: `docs/entidades/01_identidad_usuarios.puml`
- Índice: [[_Entidades]] · [[Index]]
