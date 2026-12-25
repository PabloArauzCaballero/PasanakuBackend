---
tags:
  - entidad
  - modulo/05-notificaciones-y-comunicaciones
tabla: politica_marketing
clase: PoliticaMarketing
modulo: "05 — Notificaciones y Comunicaciones"
clave_primaria: [id]
columnas: 8
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `politica_marketing`

> Módulo [[05_notificaciones|05 — Notificaciones y Comunicaciones]] · clase `PoliticaMarketing`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `descanso_desde` | TIME | — | no | — |
| `descanso_hasta` | TIME | — | no | — |
| `maximo_envios` | SMALLINT | — | no | CK: > 0 |
| `ventana_dias` | SMALLINT | — | no | CK: > 0 |
| `provisoria` | BOOLEAN | — | no | — |
| `definida_por` | UUID | FK | sí | FK, NULL, M1 |
| `vigente_desde` | TIMESTAMPTZ | UQ | no | UQ |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `definida_por` | [[usuario]] | ↗ 01 | sí | [[politica_marketing.definida_por → usuario]] |

## Entidades vecinas

[[usuario]]

## Ver también

- Justificación de negocio: [[05_notificaciones]]
- Diagramas: `docs/entidades/05_notificaciones.puml`
- Índice: [[_Entidades]] · [[Index]]
