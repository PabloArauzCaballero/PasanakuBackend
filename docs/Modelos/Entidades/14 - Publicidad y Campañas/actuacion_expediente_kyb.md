---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: actuacion_expediente_kyb
clase: ActuacionExpedienteKyb
modulo: "14 — Publicidad y Campañas"
clave_primaria: [id]
columnas: 5
fk_salientes: 2
fk_entrantes: 0
append_only: false
---

# `actuacion_expediente_kyb`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `ActuacionExpedienteKyb`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `socio_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `realizada_por` | UUID | FK | no | FK |
| `tipo` | VARCHAR(20) | — | no | CK |
| `realizada_en` | TIMESTAMPTZ | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `realizada_por` | [[usuario]] | ↗ 01 | no | [[actuacion_expediente_kyb.realizada_por → usuario]] |
| `socio_comercial_id` | [[socio_comercial]] | 14 | no | [[actuacion_expediente_kyb.socio_comercial_id → socio_comercial]] |

## Entidades vecinas

[[socio_comercial]] · [[usuario]]

## Notas del modelo

> E7: quien cargo que del expediente. APPEND_ONLY. Quien
> cargo algo no lo aprueba (R-PUB-30).

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
