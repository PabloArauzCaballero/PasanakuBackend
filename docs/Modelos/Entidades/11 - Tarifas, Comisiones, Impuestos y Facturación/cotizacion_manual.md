---
tags:
  - entidad
  - modulo/11-tarifas-comisiones-impuestos-y-facturacion
tabla: cotizacion_manual
clase: CotizacionManual
modulo: "11 — Tarifas, Comisiones, Impuestos y Facturación"
clave_primaria: [id]
columnas: 16
fk_salientes: 1
fk_entrantes: 1
append_only: false
---

# `cotizacion_manual`

> Módulo [[11_tarifas_comisiones|11 — Tarifas, Comisiones, Impuestos y Facturación]] · clase `CotizacionManual`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `fecha` | DATE | IDX | no | IDX |
| `bolivianos_por_dolar` | DECIMAL(12,6) | — | no | CK: > 0 |
| `fuente_nombre` | VARCHAR(120) | — | no | — |
| `fuente_url` | VARCHAR(500) | — | no | — |
| `pedida_por` | UUID | — | no | — |
| `pedida_en` | TIMESTAMPTZ | — | no | — |
| `resuelta_por` | UUID | — | sí | NULL |
| `resuelta_en` | TIMESTAMPTZ | — | sí | NULL |
| `motivo_rechazo` | VARCHAR(500) | — | sí | NULL |
| `motivo_autorizacion` | VARCHAR(500) | — | sí | NULL |
| `corrige_id` | UUID | FK | sí | FK, NULL |
| `motivo_correccion` | VARCHAR(500) | — | sí | NULL |
| `reemplazada_en` | TIMESTAMPTZ | — | sí | NULL |
| `estado` | VARCHAR(12) | IDX | no | CK, IDX |
| `clave_idempotencia` | UUID | UQ | no | UQ |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_cotizacion_manual_dos_personas` | CHECK | `pedida_por`, `resuelta_por` |
| `ck_cotizacion_manual_fuente` | CHECK | `fuente_nombre`, `fuente_url` |
| `ck_cotizacion_manual_resuelta` | CHECK | `corrige_id`, `estado`, `id`, `motivo_autorizacion`, `motivo_correccion`, `motivo_rechazo`, `reemplazada_en`, `resuelta_en`, `resuelta_por` |
| `uq_cotizacion_manual_autorizada` | UNIQUE parcial | `fecha` |
| `uq_cotizacion_manual_pedida` | UNIQUE parcial | `fecha` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `corrige_id` | [[cotizacion_manual]] | 11 | sí | [[cotizacion_manual.corrige_id → cotizacion_manual]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[cotizacion_manual]] | `corrige_id` | 11 | [[cotizacion_manual.corrige_id → cotizacion_manual]] |

## Entidades vecinas

[[cotizacion_manual]]

## Ver también

- Justificación de negocio: [[11_tarifas_comisiones]]
- Diagramas: `docs/entidades/11_tarifas_comisiones.puml`
- Índice: [[_Entidades]] · [[Index]]
