---
tags:
  - entidad
  - modulo/08-garantia-incumplimiento-cobranza-y-sanciones
tabla: devolucion_sin_saldo
modulo: "08 — Garantía, Incumplimiento, Cobranza y Sanciones"
clave_primaria: [id]
columnas: 9
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `devolucion_sin_saldo`

> Módulo [[08_garantia_incumplimiento|08 — Garantía, Incumplimiento, Cobranza y Sanciones]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `fondo_id` | UUID | FK IDX | no | FK, IDX |
| `camino` | VARCHAR(30) | — | no | CK |
| `transaccion_devolucion_id` | UUID | — | no | UK |
| `monto` | DECIMAL(14,2) | — | no | — |
| `moneda` | CHAR(3) | — | no | — |
| `saldo_del_fondo` | DECIMAL(16,2) | — | no | — |
| `correlation_id` | UUID | — | no | — |
| `detectado_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_devolucion_sin_saldo_falta` | CHECK | `monto`, `saldo_del_fondo` |
| `uq_devolucion_sin_saldo_hecho` | UNIQUE | `camino`, `transaccion_devolucion_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `fondo_id` | [[fondo_garantia]] | 08 | no | [[devolucion_sin_saldo.fondo_id → fondo_garantia]] |

## Entidades vecinas

[[fondo_garantia]]

## Ver también

- Justificación de negocio: [[08_garantia_incumplimiento]]
- Diagramas: `docs/entidades/08_garantia_incumplimiento.puml`
- Índice: [[_Entidades]] · [[Index]]
