---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: expediente_kyb_socio
clase: ExpedienteKybSocio
modulo: "14 — Publicidad y Campañas"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 15
fk_salientes: 3
fk_entrantes: 0
append_only: false
---

# `expediente_kyb_socio`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `ExpedienteKybSocio` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `socio_comercial_id` | UUID | FK UQ | no | FK, UQ |
| `estado` | VARCHAR(12) | IDX | no | CK, IDX |
| `cribado_id` | UUID | — | sí | NULL, polimorfica |
| `resultado_cribado` | VARCHAR(25) | — | sí | CK, NULL |
| `listas_simuladas` | BOOLEAN | — | sí | NULL |
| `kyc_representante_aprobado` | BOOLEAN | — | no | — |
| `motivo_decision` | VARCHAR(500) | — | sí | NULL |
| `abierto_por` | UUID | FK | no | FK |
| `resuelto_por` | UUID | FK | sí | FK, NULL |
| `resuelto_en` | TIMESTAMPTZ | — | sí | NULL |
| `clave_idempotencia` | VARCHAR(100) | UQ | no | UQ |
| `creado_en` | TIMESTAMPTZ | — | no | — |
| `actualizado_en` | TIMESTAMPTZ | — | no | — |
| `version` | INTEGER | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_expediente_kyb_socio_aprobado` | CHECK | `cribado_id`, `estado`, `kyc_representante_aprobado`, `resuelto_en`, `resuelto_por`, `resultado_cribado` |
| `ck_expediente_kyb_socio_cuatro_ojos` | CHECK | `abierto_por`, `resuelto_por` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `abierto_por` | [[usuario]] | ↗ 01 | no | [[expediente_kyb_socio.abierto_por → usuario]] |
| `resuelto_por` | [[usuario]] | ↗ 01 | sí | [[expediente_kyb_socio.resuelto_por → usuario]] |
| `socio_comercial_id` | [[socio_comercial]] | 14 | no | [[expediente_kyb_socio.socio_comercial_id → socio_comercial]] |

## Entidades vecinas

[[socio_comercial]] · [[usuario]]

## Notas del modelo

> MKT Ola 2 (CU-143, D11): expediente KYB del socio.
> El socio pasa a ACTIVO solo con el expediente
> APROBADO (R-PUB-12, trigger). Quien lo abre no lo
> aprueba. cribado_id apunta por valor al cribado de
> cumplimiento (sin FK entre servicios, ADR-017).
> Los documentos viven en MinIO (ADR-034); aca solo
> la clave del objeto y su huella.

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
