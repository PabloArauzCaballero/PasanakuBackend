---
tags:
  - entidad
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
tabla: operacion_evaluada_uif
clase: OperacionEvaluadaUif
modulo: "12 — Cumplimiento Regulatorio y Consumidor Financiero"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 19
fk_salientes: 0
fk_entrantes: 0
append_only: false
---

# `operacion_evaluada_uif`

> Módulo [[12_cumplimiento_asfi|12 — Cumplimiento Regulatorio y Consumidor Financiero]] · clase `OperacionEvaluadaUif` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `transaccion_id` | UUID | UQ | no | UQ |
| `secuencia` | BIGINT | IDX | no | IDX |
| `usuario_id` | UUID | IDX | sí | NULL, IDX |
| `tipo_transaccion` | VARCHAR(30) | — | no | — |
| `concepto_operacion` | VARCHAR(30) | — | no | CK |
| `monto` | DECIMAL(16,2) | — | no | CK: > 0 |
| `moneda` | CHAR(3) | — | no | — |
| `tipo_cambio_aplicado` | DECIMAL(12,6) | — | sí | NULL |
| `cotizacion_id` | UUID | IDX | sí | NULL, IDX |
| `cotizacion_fecha` | DATE | — | sí | NULL |
| `cotizacion_fuente` | VARCHAR(15) | — | sí | NULL |
| `monto_equivalente_usd` | DECIMAL(16,2) | — | sí | NULL |
| `fecha_operacion` | DATE | IDX | no | IDX |
| `ocurrida_en` | TIMESTAMPTZ | — | no | — |
| `estado` | VARCHAR(25) | IDX | no | CK, IDX |
| `evaluada_en` | TIMESTAMPTZ | — | sí | NULL |
| `cotejada_en` | TIMESTAMPTZ | — | sí | NULL |
| `registrada_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_opevaluif_con_cotizacion` | CHECK | `cotizacion_fecha`, `cotizacion_fuente`, `cotizacion_id`, `estado`, `fecha_operacion`, `moneda` |
| `ck_opevaluif_estado_coherente` | CHECK | `estado`, `evaluada_en`, `monto_equivalente_usd`, `tipo_cambio_aplicado`, `usuario_id` |

## Notas del modelo

> Una fila por transaccion confirmada del libro, tenga o no
> formulario. Es lo que permite acumular por ventana sin leer
> otra base, repetir sin duplicar y comparar lo que debia
> reportarse con lo reportado (CU-41, CU-42).
> La persona no la ve: cae en la politica reservada.

## Ver también

- Justificación de negocio: [[12_cumplimiento_asfi]]
- Diagramas: `docs/entidades/12_cumplimiento_asfi.puml`
- Índice: [[_Entidades]] · [[Index]]
