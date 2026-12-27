---
tags:
  - entidad
  - modulo/05-notificaciones-y-comunicaciones
tabla: senal_de_vida
modulo: "05 — Notificaciones y Comunicaciones"
clave_primaria: [id]
columnas: 3
fk_salientes: 0
fk_entrantes: 0
append_only: false
---

# `senal_de_vida`

> Módulo [[05_notificaciones|05 — Notificaciones y Comunicaciones]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `emisor` | VARCHAR(40) | UQ | no | UQ |
| `ultima_en` | TIMESTAMPTZ | — | no | — |

## Ver también

- Justificación de negocio: [[05_notificaciones]]
- Diagramas: `docs/entidades/05_notificaciones.puml`
- Índice: [[_Entidades]] · [[Index]]
