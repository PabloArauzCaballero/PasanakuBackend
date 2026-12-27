---
tags:
  - entidad
  - modulo/08-garantia-incumplimiento-cobranza-y-sanciones
tabla: aviso_de_mora
clase: AvisoDeMora
modulo: "08 — Garantía, Incumplimiento, Cobranza y Sanciones"
clave_primaria: [id]
columnas: 16
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `aviso_de_mora`

> Módulo [[08_garantia_incumplimiento|08 — Garantía, Incumplimiento, Cobranza y Sanciones]] · clase `AvisoDeMora`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `obligacion_id` | UUID | UQ | no | UQ |
| `evento_id` | UUID | — | no | — |
| `correlation_id` | UUID | — | no | — |
| `grupo_id` | UUID | — | no | — |
| `periodo_id` | UUID | — | no | — |
| `cupo_id` | UUID | — | no | — |
| `participante_id` | UUID | — | no | — |
| `registro_id` | UUID | FK IDX | sí | FK, NULL, IDX |
| `estado` | VARCHAR(25) | — | no | CK |
| `espera` | VARCHAR(15) | — | sí | CK, NULL |
| `intentos` | INTEGER | — | no | — |
| `proximo_intento_en` | TIMESTAMPTZ | — | no | — |
| `esperando_desde` | TIMESTAMPTZ | — | sí | NULL |
| `recibido_en` | TIMESTAMPTZ | — | no | — |
| `actualizado_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_aviso_de_mora_espera_con_fecha` | CHECK | `espera`, `esperando_desde` |
| `ck_aviso_de_mora_por_confirmar` | CHECK | `estado`, `registro_id` |
| `ix_aviso_de_mora_por_retomar` | INDEX parcial | `proximo_intento_en`, `id` |
| `uq_aviso_de_mora_obligacion` | UNIQUE | `obligacion_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `registro_id` | [[registro_incumplimiento]] | 08 | sí | [[aviso_de_mora.registro_id → registro_incumplimiento]] |

## Entidades vecinas

[[registro_incumplimiento]]

## Ver también

- Justificación de negocio: [[08_garantia_incumplimiento]]
- Diagramas: `docs/entidades/08_garantia_incumplimiento.puml`
- Índice: [[_Entidades]] · [[Index]]
