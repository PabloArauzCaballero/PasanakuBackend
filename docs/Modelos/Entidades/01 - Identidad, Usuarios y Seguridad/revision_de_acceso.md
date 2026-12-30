---
tags:
  - entidad
  - modulo/01-identidad-usuarios-y-seguridad
tabla: revision_de_acceso
modulo: "01 — Identidad, Usuarios y Seguridad"
clave_primaria: [id]
columnas: 8
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `revision_de_acceso`

> Módulo [[01_identidad_usuarios|01 — Identidad, Usuarios y Seguridad]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `revisada_por` | UUID | FK IDX | no | FK, IDX |
| `revisada_en` | TIMESTAMPTZ | IDX | no | IDX |
| `asignaciones_vivas` | INTEGER | — | no | CK: >= 0 |
| `asignaciones_sin_uso` | INTEGER | — | no | CK: >= 0 |
| `dias_sin_uso` | INTEGER | — | no | CK: >= 1 |
| `observacion` | VARCHAR(200) | — | sí | NULL |
| `clave_idempotencia` | VARCHAR(80) | UQ | no | UQ |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `revisada_por` | [[usuario]] | 01 | no | [[revision_de_acceso.revisada_por → usuario]] |

## Entidades vecinas

[[usuario]]

## Ver también

- Justificación de negocio: [[01_identidad_usuarios]]
- Diagramas: `docs/entidades/01_identidad_usuarios.puml`
- Índice: [[_Entidades]] · [[Index]]
