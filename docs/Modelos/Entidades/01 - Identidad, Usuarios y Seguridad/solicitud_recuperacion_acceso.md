---
tags:
  - entidad
  - modulo/01-identidad-usuarios-y-seguridad
tabla: solicitud_recuperacion_acceso
modulo: "01 — Identidad, Usuarios y Seguridad"
clave_primaria: [id]
columnas: 15
fk_salientes: 4
fk_entrantes: 0
append_only: false
---

# `solicitud_recuperacion_acceso`

> Módulo [[01_identidad_usuarios|01 — Identidad, Usuarios y Seguridad]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `usuario_id` | UUID | FK IDX | no | FK, IDX |
| `alcance` | VARCHAR(10) | — | no | CK: CLAVE|FACTOR |
| `estado` | VARCHAR(12) | — | no | CK: PENDIENTE|APROBADA|RECHAZADA|EMITIDA|COMPLETADA|VENCIDA |
| `solicitada_por` | UUID | FK | sí | FK, NULL |
| `solicitada_en` | TIMESTAMPTZ | — | no | — |
| `motivo` | VARCHAR(200) | — | no | — |
| `decidida_por` | UUID | FK | sí | FK, NULL |
| `decidida_en` | TIMESTAMPTZ | — | sí | NULL |
| `motivo_decision` | VARCHAR(200) | — | sí | NULL |
| `enfriamiento_hasta` | TIMESTAMPTZ | — | sí | NULL |
| `token_id` | UUID | FK UQ | sí | FK, NULL, UQ |
| `emitida_en` | TIMESTAMPTZ | — | sí | NULL |
| `completada_en` | TIMESTAMPTZ | — | sí | NULL |
| `clave_idempotencia` | VARCHAR(80) | UQ | no | UQ |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_recuperacion_decision_completa` | CHECK | `decidida_en`, `decidida_por`, `enfriamiento_hasta`, `estado`, `motivo_decision` |
| `ck_recuperacion_no_autoaprobada` | CHECK | `decidida_por`, `usuario_id` |
| `uq_recuperacion_viva` | UNIQUE parcial | `usuario_id`, `alcance` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `decidida_por` | [[usuario]] | 01 | sí | [[solicitud_recuperacion_acceso.decidida_por → usuario]] |
| `solicitada_por` | [[usuario]] | 01 | sí | [[solicitud_recuperacion_acceso.solicitada_por → usuario]] |
| `token_id` | [[token_verificacion]] | 01 | sí | [[solicitud_recuperacion_acceso.token_id → token_verificacion]] |
| `usuario_id` | [[usuario]] | 01 | no | [[solicitud_recuperacion_acceso.usuario_id → usuario]] |

## Entidades vecinas

[[token_verificacion]] · [[usuario]]

## Ver también

- Justificación de negocio: [[01_identidad_usuarios]]
- Diagramas: `docs/entidades/01_identidad_usuarios.puml`
- Índice: [[_Entidades]] · [[Index]]
