---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: denuncia_resena
clase: DenunciaResena
modulo: "14 — Publicidad y Campañas"
clave_primaria: [id]
columnas: 8
fk_salientes: 2
fk_entrantes: 0
append_only: false
---

# `denuncia_resena`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `DenunciaResena`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `resena_compra_id` | UUID | FK IDX | no | FK, IDX |
| `denunciada_por` | UUID | FK | no | FK |
| `motivo` | VARCHAR(20) | — | no | CK |
| `detalle` | VARCHAR(500) | — | sí | NULL |
| `estado` | VARCHAR(12) | — | no | CK |
| `clave_idempotencia` | VARCHAR(100) | UQ | no | UQ |
| `creada_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `uq_denuncia_resena_denunciante` | UNIQUE | `resena_compra_id`, `denunciada_por` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `denunciada_por` | [[usuario]] | ↗ 01 | no | [[denuncia_resena.denunciada_por → usuario]] |
| `resena_compra_id` | [[resena_compra]] | 14 | no | [[denuncia_resena.resena_compra_id → resena_compra]] |

## Entidades vecinas

[[resena_compra]] · [[usuario]]

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
