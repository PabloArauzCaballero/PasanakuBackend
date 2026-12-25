---
tags:
  - entidad
  - modulo/08-garantia-incumplimiento-cobranza-y-sanciones
tabla: constancia_aviso_expediente
clase: ConstanciaAvisoExpediente
modulo: "08 — Garantía, Incumplimiento, Cobranza y Sanciones"
clave_primaria: [id]
columnas: 8
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `constancia_aviso_expediente`

> Módulo [[08_garantia_incumplimiento|08 — Garantía, Incumplimiento, Cobranza y Sanciones]] · clase `ConstanciaAvisoExpediente`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `registro_id` | UUID | FK IDX | no | FK, IDX |
| `tipo` | VARCHAR(25) | — | no | CK |
| `origen` | VARCHAR(10) | — | no | CK |
| `guardado_en` | TIMESTAMPTZ | — | no | — |
| `limite` | TIMESTAMPTZ | — | no | — |
| `evento_id` | UUID | — | no | — |
| `registrada_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_constancia_aviso_expediente_tipo` | CHECK | `tipo` |
| `ck_constancia_aviso_limite_posterior` | CHECK | `guardado_en`, `limite`, `registrada_en` |
| `uq_constancia_aviso_expediente_guardado` | UNIQUE | `registro_id`, `tipo`, `origen`, `guardado_en` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `registro_id` | [[registro_incumplimiento]] | 08 | no | [[constancia_aviso_expediente.registro_id → registro_incumplimiento]] |

## Entidades vecinas

[[registro_incumplimiento]]

## Ver también

- Justificación de negocio: [[08_garantia_incumplimiento]]
- Diagramas: `docs/entidades/08_garantia_incumplimiento.puml`
- Índice: [[_Entidades]] · [[Index]]
