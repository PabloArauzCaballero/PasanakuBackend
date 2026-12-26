---
tags:
  - entidad
  - modulo/05-notificaciones-y-comunicaciones
tabla: permiso_marketing
clase: PermisoMarketing
modulo: "05 — Notificaciones y Comunicaciones"
clave_primaria: [id]
columnas: 6
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `permiso_marketing`

> Módulo [[05_notificaciones|05 — Notificaciones y Comunicaciones]] · clase `PermisoMarketing`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `usuario_id` | UUID | FK UQ | no | FK, UQ+canal, M1 |
| `canal` | VARCHAR(15) | — | no | CK |
| `otorgado` | BOOLEAN | — | no | — |
| `version_texto` | VARCHAR(20) | — | no | — |
| `ocurrido_en` | TIMESTAMPTZ | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `usuario_id` | [[usuario]] | ↗ 01 | no | [[permiso_marketing.usuario_id → usuario]] |

## Entidades vecinas

[[usuario]]

## Ver también

- Justificación de negocio: [[05_notificaciones]]
- Diagramas: `docs/entidades/05_notificaciones.puml`
- Índice: [[_Entidades]] · [[Index]]
