---
tags:
  - entidad
  - modulo/11-tarifas-comisiones-impuestos-y-facturacion
tabla: cotizacion_manual
clase: CotizacionManual
modulo: "11 — Tarifas, Comisiones, Impuestos y Facturación"
clave_primaria: [id]
columnas: 12
fk_salientes: 0
fk_entrantes: 0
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
| `estado` | VARCHAR(12) | IDX | no | CK, IDX |
| `clave_idempotencia` | UUID | UQ | no | UQ |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_cotizacion_manual_dos_personas` | CHECK | `pedida_por`, `resuelta_por` |
| `ck_cotizacion_manual_fuente` | CHECK | `fuente_nombre`, `fuente_url` |
| `ck_cotizacion_manual_resuelta` | CHECK | `estado`, `motivo_rechazo`, `resuelta_en`, `resuelta_por` |
| `uq_cotizacion_manual_viva` | UNIQUE parcial | `fecha` |

## Ver también

- Justificación de negocio: [[11_tarifas_comisiones]]
- Diagramas: `docs/entidades/11_tarifas_comisiones.puml`
- Índice: [[_Entidades]] · [[Index]]
