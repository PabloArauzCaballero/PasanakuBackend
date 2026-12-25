---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: coincidencia_por_aclarar
clase: CoincidenciaPorAclarar
modulo: "14 — Publicidad y Campañas"
clave_primaria: [id]
columnas: 8
fk_salientes: 3
fk_entrantes: 0
append_only: false
---

# `coincidencia_por_aclarar`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `CoincidenciaPorAclarar`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `socio_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `cribado_id` | UUID | UQ | no | UQ, polimorfica |
| `estado` | VARCHAR(12) | — | no | CK |
| `confirmada_por` | UUID | FK | sí | FK, NULL |
| `recibida_en` | TIMESTAMPTZ | — | no | — |
| `aclarada_por` | UUID | FK | sí | FK, NULL |
| `aclarada_en` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_coincidencia_por_aclarar_cierre` | CHECK | `aclarada_en`, `aclarada_por`, `confirmada_por`, `estado` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `aclarada_por` | [[usuario]] | ↗ 01 | sí | [[coincidencia_por_aclarar.aclarada_por → usuario]] |
| `confirmada_por` | [[usuario]] | ↗ 01 | sí | [[coincidencia_por_aclarar.confirmada_por → usuario]] |
| `socio_comercial_id` | [[socio_comercial]] | 14 | no | [[coincidencia_por_aclarar.socio_comercial_id → socio_comercial]] |

## Entidades vecinas

[[socio_comercial]] · [[usuario]]

## Notas del modelo

> E7 (condicion 168): cumplimiento confirmo una
> coincidencia y aca no hay control anotado. Frena
> igual, sin inventar el control (R-PUB-35).

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
