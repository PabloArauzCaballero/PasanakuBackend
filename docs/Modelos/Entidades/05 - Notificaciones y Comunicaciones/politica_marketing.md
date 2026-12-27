---
tags:
  - entidad
  - modulo/05-notificaciones-y-comunicaciones
tabla: politica_marketing
clase: PoliticaMarketing
modulo: "05 — Notificaciones y Comunicaciones"
clave_primaria: [id]
columnas: 10
fk_salientes: 3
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
| `aprobada_por` | UUID | FK | sí | FK, NULL, M1 |
| `propuesta_id` | UUID | FK UQ | sí | FK, NULL, UQ |
| `vigente_desde` | TIMESTAMPTZ | UQ | no | UQ |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_politica_marketing_cuatro_ojos` | CHECK | `aprobada_por`, `definida_por`, `propuesta_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `aprobada_por` | [[usuario]] | ↗ 01 | sí | [[politica_marketing.aprobada_por → usuario]] |
| `definida_por` | [[usuario]] | ↗ 01 | sí | [[politica_marketing.definida_por → usuario]] |
| `propuesta_id` | [[propuesta_politica_marketing]] | ↗ 02 | sí | [[politica_marketing.propuesta_id → propuesta_politica_marketing]] |

## Entidades vecinas

[[propuesta_politica_marketing]] · [[usuario]]

## Ver también

- Justificación de negocio: [[05_notificaciones]]
- Diagramas: `docs/entidades/05_notificaciones.puml`
- Índice: [[_Entidades]] · [[Index]]
