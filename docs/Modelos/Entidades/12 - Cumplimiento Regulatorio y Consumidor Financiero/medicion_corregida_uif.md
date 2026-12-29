---
tags:
  - entidad
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
  - append-only
tabla: medicion_corregida_uif
clase: MedicionCorregidaUif
modulo: "12 — Cumplimiento Regulatorio y Consumidor Financiero"
clave_primaria: [id]
columnas: 11
fk_salientes: 0
fk_entrantes: 0
append_only: true
---

# `medicion_corregida_uif`

> Módulo [[12_cumplimiento_asfi|12 — Cumplimiento Regulatorio y Consumidor Financiero]] · clase `MedicionCorregidaUif` · **append-only** (sin `UPDATE`/`DELETE`)

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `transaccion_id` | UUID | UQ | no | UQ+cotizacion_anterior_id |
| `cotizacion_anterior_id` | UUID | — | no | — |
| `usuario_id` | UUID | IDX | no | IDX |
| `cambio_anterior` | DECIMAL(12,6) | — | no | CK: > 0 |
| `usd_anterior` | DECIMAL(16,2) | — | no | CK: >= 0 |
| `medida_anterior_en` | TIMESTAMPTZ | — | no | — |
| `cotizacion_nueva_id` | UUID | — | no | — |
| `cambio_nuevo` | DECIMAL(12,6) | — | no | CK: > 0 |
| `usd_nuevo` | DECIMAL(16,2) | — | no | CK: >= 0 |
| `corregida_en` | TIMESTAMPTZ | IDX | no | IDX |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_medcorr_otra_cotizacion` | CHECK | `cotizacion_anterior_id`, `cotizacion_nueva_id` |

## Notas del modelo

> Append-only (R-UIF-23): la medida vieja y la nueva, una al
> lado de la otra. El formulario ya generado no se toca; lo que
> da con la medida nueva queda en formulario_medido_de_nuevo_uif.

## Ver también

- Justificación de negocio: [[12_cumplimiento_asfi]]
- Diagramas: `docs/entidades/12_cumplimiento_asfi.puml`
- Índice: [[_Entidades]] · [[Index]]
