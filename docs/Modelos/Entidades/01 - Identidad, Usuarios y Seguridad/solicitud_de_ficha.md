---
tags:
  - entidad
  - modulo/01-identidad-usuarios-y-seguridad
tabla: solicitud_de_ficha
modulo: "01 — Identidad, Usuarios y Seguridad"
clave_primaria: [id]
columnas: 11
fk_salientes: 3
fk_entrantes: 0
append_only: false
---

# `solicitud_de_ficha`

> Módulo [[01_identidad_usuarios|01 — Identidad, Usuarios y Seguridad]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `usuario_id` | UUID | FK IDX | no | FK, IDX |
| `departamento` | VARCHAR(60) | — | no | — |
| `cargo` | VARCHAR(80) | — | no | — |
| `motivo` | VARCHAR(160) | — | no | — |
| `estado` | VARCHAR(10) | — | no | CK: PENDIENTE|APROBADA|RECHAZADA |
| `pedida_por` | UUID | FK | no | FK |
| `pedida_en` | TIMESTAMPTZ | — | no | — |
| `resuelta_por` | UUID | FK | sí | NULL, FK |
| `resuelta_en` | TIMESTAMPTZ | — | sí | NULL |
| `motivo_resolucion` | VARCHAR(160) | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_solicitud_de_ficha_personas` | CHECK | `pedida_por`, `resuelta_por`, `usuario_id` |
| `ck_solicitud_de_ficha_resolucion` | CHECK | `estado`, `motivo_resolucion`, `resuelta_en`, `resuelta_por` |
| `uq_solicitud_de_ficha_pendiente` | UNIQUE parcial | `usuario_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `pedida_por` | [[usuario]] | 01 | no | [[solicitud_de_ficha.pedida_por → usuario]] |
| `resuelta_por` | [[usuario]] | 01 | sí | [[solicitud_de_ficha.resuelta_por → usuario]] |
| `usuario_id` | [[usuario]] | 01 | no | [[solicitud_de_ficha.usuario_id → usuario]] |

## Entidades vecinas

[[usuario]]

## Ver también

- Justificación de negocio: [[01_identidad_usuarios]]
- Diagramas: `docs/entidades/01_identidad_usuarios.puml`
- Índice: [[_Entidades]] · [[Index]]
