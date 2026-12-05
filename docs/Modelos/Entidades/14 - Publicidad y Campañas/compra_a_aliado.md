---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: compra_a_aliado
clase: CompraAAliado
modulo: "14 — Publicidad y Campañas"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 15
fk_salientes: 3
fk_entrantes: 3
append_only: false
---

# `compra_a_aliado`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `CompraAAliado` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `publicacion_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `socio_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `comprada_por` | UUID | FK IDX | no | FK, IDX |
| `cuenta_billetera_id` | UUID | — | no | polimorfica |
| `retencion_id` | UUID | UQ | sí | NULL, UQ |
| `monto` | DECIMAL(14,2) | — | no | CK: > 0 |
| `moneda` | CHAR(3) | — | no | — |
| `estado` | VARCHAR(20) | IDX | no | CK, IDX |
| `clave_idempotencia` | VARCHAR(100) | UQ | no | UQ |
| `expira_en` | TIMESTAMPTZ | — | sí | NULL |
| `transaccion_pago_id` | UUID | — | sí | NULL |
| `motivo_cierre` | VARCHAR(40) | — | sí | NULL |
| `creada_en` | TIMESTAMPTZ | — | no | — |
| `actualizada_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_compra_a_aliado_moneda` | CHECK | `moneda` |
| `ck_compra_a_aliado_retenida` | CHECK | `estado`, `retencion_id` |
| `ix_compra_a_aliado_pendientes` | INDEX parcial | `actualizada_en` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `comprada_por` | [[usuario]] | ↗ 01 | no | [[compra_a_aliado.comprada_por → usuario]] |
| `publicacion_comercial_id` | [[publicacion_comercial]] | 14 | no | [[compra_a_aliado.publicacion_comercial_id → publicacion_comercial]] |
| `socio_comercial_id` | [[socio_comercial]] | 14 | no | [[compra_a_aliado.socio_comercial_id → socio_comercial]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[compra_a_aliado_operacion]] | `compra_a_aliado_id` | 14 | [[compra_a_aliado_operacion.compra_a_aliado_id → compra_a_aliado]] |
| [[resena_compra]] | `compra_a_aliado_id` | 14 | [[resena_compra.compra_a_aliado_id → compra_a_aliado]] |
| [[sugerencia_socio]] | `compra_a_aliado_id` | 14 | [[sugerencia_socio.compra_a_aliado_id → compra_a_aliado]] |

## Entidades vecinas

[[compra_a_aliado_operacion]] · [[publicacion_comercial]] · [[resena_compra]] · [[socio_comercial]] · [[sugerencia_socio]] · [[usuario]]

## Notas del modelo

> CORR-C H5: compra con retencion CU-13 COMPRA_A_ALIADO
> (7 dias). La plata NO pasa por aca: el saldo lo retiene
> y lo ejecuta nucleo_financiero; cuenta_billetera_id,
> retencion_id y transaccion_pago_id son referencias
> logicas sin FK (regla 98.1.1). Cada cambio de estado es
> un UPDATE con la precondicion en el WHERE (R-PUB-08).
> clave_idempotencia UNIQUE: el doble envio devuelve la
> misma compra. El organizador no aparece (RN-18).

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
