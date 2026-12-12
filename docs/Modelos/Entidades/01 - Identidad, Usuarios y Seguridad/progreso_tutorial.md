---
tags:
  - entidad
  - modulo/01-identidad-usuarios-y-seguridad
tabla: progreso_tutorial
clase: ProgresoTutorial
modulo: "01 — Identidad, Usuarios y Seguridad"
clave_primaria: [id]
columnas: 11
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `progreso_tutorial`

> Módulo [[01_identidad_usuarios|01 — Identidad, Usuarios y Seguridad]] · clase `ProgresoTutorial`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `usuario_id` | UUID | FK IDX | no | FK, IDX |
| `tutorial_id` | VARCHAR(64) | UQ | no | UQ+usuario_id |
| `version` | VARCHAR(16) | — | no | — |
| `estado` | VARCHAR(15) | — | no | CK: pendiente|en-progreso|completado|omitido |
| `paso_id` | VARCHAR(64) | — | sí | NULL |
| `indice` | INTEGER | — | no | CK: >= 0 |
| `iniciado_en` | TIMESTAMPTZ | — | no | — |
| `terminado_en` | TIMESTAMPTZ | — | sí | NULL |
| `ultima_interaccion` | TIMESTAMPTZ | — | no | — |
| `repeticiones` | INTEGER | — | no | CK: >= 0 |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `usuario_id` | [[usuario]] | 01 | no | [[progreso_tutorial.usuario_id → usuario]] |

## Entidades vecinas

[[usuario]]

## Ver también

- Justificación de negocio: [[01_identidad_usuarios]]
- Diagramas: `docs/entidades/01_identidad_usuarios.puml`
- Índice: [[_Entidades]] · [[Index]]
