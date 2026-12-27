---
tags:
  - entidad
  - modulo/05-notificaciones-y-comunicaciones
tabla: campana_push
clase: CampanaPush
modulo: "05 — Notificaciones y Comunicaciones"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 18
fk_salientes: 2
fk_entrantes: 0
append_only: false
---

# `campana_push`

> Módulo [[05_notificaciones|05 — Notificaciones y Comunicaciones]] · clase `CampanaPush` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `nombre` | VARCHAR(80) | — | no | — |
| `titulo` | VARCHAR(50) | — | no | — |
| `cuerpo` | VARCHAR(150) | — | no | — |
| `ruta` | VARCHAR(120) | — | no | — |
| `publico` | VARCHAR(20) | — | no | CK |
| `objetivo` | VARCHAR(20) | — | no | CK |
| `estado` | VARCHAR(15) | IDX | no | CK, IDX |
| `programada_para` | TIMESTAMPTZ | IDX | sí | NULL, IDX |
| `creada_por` | UUID | FK | no | FK, M1 |
| `creada_en` | TIMESTAMPTZ | IDX | no | IDX |
| `edicion` | INTEGER | — | no | — |
| `revisada_por` | UUID | FK | sí | FK, NULL, M1 |
| `revisada_en` | TIMESTAMPTZ | — | sí | NULL |
| `motivo_rechazo` | VARCHAR(300) | — | sí | NULL |
| `preparada_en` | TIMESTAMPTZ | — | sí | NULL |
| `finalizada_en` | TIMESTAMPTZ | — | sí | NULL |
| `clave_idempotencia` | UUID | UQ | no | UQ |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `creada_por` | [[usuario]] | ↗ 01 | no | [[campana_push.creada_por → usuario]] |
| `revisada_por` | [[usuario]] | ↗ 01 | sí | [[campana_push.revisada_por → usuario]] |

## Entidades vecinas

[[usuario]]

## Ver también

- Justificación de negocio: [[05_notificaciones]]
- Diagramas: `docs/entidades/05_notificaciones.puml`
- Índice: [[_Entidades]] · [[Index]]
