---
tags:
  - entidad
  - modulo/10-billetera-custodia-y-dinero-electronico
tabla: cuota_de_restitucion
clase: CuotaDeRestitucion
modulo: "10 — Billetera, Custodia y Dinero Electrónico"
clave_primaria: [id]
columnas: 5
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `cuota_de_restitucion`

> Módulo [[10_billetera_custodia|10 — Billetera, Custodia y Dinero Electrónico]] · clase `CuotaDeRestitucion`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `acto_id` | UUID | FK UQ | no | FK, UQ+numero |
| `numero` | SMALLINT | — | no | — |
| `vence_en` | DATE | — | no | — |
| `monto` | NUMERIC(16,2) | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_cuota_restitucion_monto` | CHECK | `monto`, `numero` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `acto_id` | [[acto_de_restitucion]] | 10 | no | [[cuota_de_restitucion.acto_id → acto_de_restitucion]] |

## Entidades vecinas

[[acto_de_restitucion]]

## Ver también

- Justificación de negocio: [[10_billetera_custodia]]
- Diagramas: `docs/entidades/10_billetera_custodia.puml`
- Índice: [[_Entidades]] · [[Index]]
