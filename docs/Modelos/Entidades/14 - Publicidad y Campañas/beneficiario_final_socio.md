---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: beneficiario_final_socio
clase: BeneficiarioFinalSocio
modulo: "14 — Publicidad y Campañas"
clave_primaria: [id]
columnas: 13
fk_salientes: 2
fk_entrantes: 1
append_only: false
---

# `beneficiario_final_socio`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `BeneficiarioFinalSocio`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `socio_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `nombre` | VARCHAR(150) | — | no | — |
| `documento` | VARCHAR(20) | — | no | — |
| `criterio` | VARCHAR(15) | — | no | CK |
| `porcentaje` | DECIMAL(5,2) | — | sí | NULL |
| `expuesto_politicamente` | BOOLEAN | — | no | — |
| `cribado_id` | UUID | — | sí | NULL, polimorfica |
| `resultado_cribado` | VARCHAR(25) | — | sí | CK, NULL |
| `listas_simuladas` | BOOLEAN | — | sí | NULL |
| `declarado_por` | UUID | FK | no | FK |
| `declarado_en` | TIMESTAMPTZ | — | no | — |
| `sustituido_en` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_beneficiario_final_socio_cribado` | CHECK | `cribado_id`, `resultado_cribado` |
| `ck_beneficiario_final_socio_porcentaje` | CHECK | `criterio`, `porcentaje` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `declarado_por` | [[usuario]] | ↗ 01 | no | [[beneficiario_final_socio.declarado_por → usuario]] |
| `socio_comercial_id` | [[socio_comercial]] | 14 | no | [[beneficiario_final_socio.socio_comercial_id → socio_comercial]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[posible_vinculo_negocio]] | `beneficiario_final_socio_id` | 14 | [[posible_vinculo_negocio.beneficiario_final_socio_id → beneficiario_final_socio]] |

## Entidades vecinas

[[posible_vinculo_negocio]] · [[socio_comercial]] · [[usuario]]

## Notas del modelo

> E7 (CU-143): beneficiario final en cascada (D.S. 4904,
> art. 17): participacion, control por otros medios o
> maximo cargo gerencial. Una declaracion nueva sustituye
> a la anterior, que no se borra (R-PUB-34).

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
