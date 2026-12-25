---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: codigo_de_entrega
clase: CodigoDeEntrega
modulo: "14 — Publicidad y Campañas"
clave_primaria: [id]
columnas: 8
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `codigo_de_entrega`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `CodigoDeEntrega`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `compra_a_aliado_id` | UUID | FK IDX | no | FK, IDX |
| `codigo_hash` | VARCHAR(64) | — | no | — |
| `emitido_en` | TIMESTAMPTZ | — | no | — |
| `vence_en` | TIMESTAMPTZ | — | no | — |
| `intentos` | SMALLINT | — | no | CK: >= 0 |
| `usado_en` | TIMESTAMPTZ | — | sí | NULL |
| `anulado_en` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_codigo_de_entrega_cierre` | CHECK | `anulado_en`, `usado_en` |
| `ck_codigo_de_entrega_hash` | CHECK | `codigo_hash` |
| `ck_codigo_de_entrega_vigencia` | CHECK | `emitido_en`, `vence_en` |
| `uq_codigo_de_entrega_vigente` | UNIQUE parcial | `compra_a_aliado_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `compra_a_aliado_id` | [[compra_a_aliado]] | 14 | no | [[codigo_de_entrega.compra_a_aliado_id → compra_a_aliado]] |

## Entidades vecinas

[[compra_a_aliado]]

## Notas del modelo

> E3 (CU-160): un solo codigo vigente por compra, de un
> uso, 10 minutos, 5 intentos. Se guarda su HMAC con
> pepper, nunca el codigo (regla 90.2.9). Sin un codigo
> USADO la compra no pasa a ENTREGA_CONFIRMADA (R-PUB-21).

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
