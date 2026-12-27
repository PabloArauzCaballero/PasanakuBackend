---
tags:
  - entidad
  - modulo/10-billetera-custodia-y-dinero-electronico
tabla: resolucion_recarga_sin_acreditar
modulo: "10 — Billetera, Custodia y Dinero Electrónico"
clave_primaria: [id]
columnas: 11
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `resolucion_recarga_sin_acreditar`

> Módulo [[10_billetera_custodia|10 — Billetera, Custodia y Dinero Electrónico]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `recarga_sin_acreditar_id` | UUID | FK IDX | no | FK, IDX |
| `accion` | VARCHAR(20) | — | no | CK: ACREDITAR|ANULAR |
| `motivo` | VARCHAR(300) | — | no | — |
| `estado` | VARCHAR(10) | IDX | no | CK: PENDIENTE|APROBADA|RECHAZADA, IDX |
| `propuesta_por` | UUID | — | no | — |
| `propuesta_en` | TIMESTAMPTZ | — | no | — |
| `revisada_por` | UUID | — | sí | NULL |
| `revisada_en` | TIMESTAMPTZ | — | sí | NULL |
| `motivo_rechazo` | VARCHAR(300) | — | sí | NULL |
| `clave_idempotencia` | UUID | UQ | no | UQ |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_resolucion_recarga_cuatro_ojos` | CHECK | `propuesta_por`, `revisada_por` |
| `ck_resolucion_recarga_rechazo` | CHECK | `estado`, `motivo_rechazo` |
| `ck_resolucion_recarga_revision` | CHECK | `estado`, `revisada_en`, `revisada_por` |
| `uq_resolucion_recarga_sin_acreditar_viva` | UNIQUE parcial | `recarga_sin_acreditar_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `recarga_sin_acreditar_id` | [[recarga_sin_acreditar]] | 10 | no | [[resolucion_recarga_sin_acreditar.recarga_sin_acreditar_id → recarga_sin_acreditar]] |

## Entidades vecinas

[[recarga_sin_acreditar]]

## Ver también

- Justificación de negocio: [[10_billetera_custodia]]
- Diagramas: `docs/entidades/10_billetera_custodia.puml`
- Índice: [[_Entidades]] · [[Index]]
