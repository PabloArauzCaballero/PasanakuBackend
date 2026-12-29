---
tags:
  - entidad
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
tabla: freno_de_salidas
clase: FrenoDeSalidas
modulo: "12 — Cumplimiento Regulatorio y Consumidor Financiero"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 7
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `freno_de_salidas`

> Módulo [[12_cumplimiento_asfi|12 — Cumplimiento Regulatorio y Consumidor Financiero]] · clase `FrenoDeSalidas` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `usuario_id` | UUID | IDX | no | IDX |
| `causa` | VARCHAR(20) | — | no | CK |
| `origen_id` | UUID | UQ | no | UQ, polimorfica |
| `puesto_en` | TIMESTAMPTZ | — | no | — |
| `liberado_por` | UUID | FK | sí | FK, NULL |
| `liberado_en` | TIMESTAMPTZ | IDX | sí | NULL, IDX |

## Notas del modelo

> Mientras una persona tenga un freno sin liberado_en, no saca
> dinero; lo que le entra, entra. El de alta lo libera el
> sistema al cribarla sin coincidencias; el de una coincidencia,
> una persona distinta de quien la descarto (R-UIF-22).
> Reservado: la persona no lo ve ni se le dice.

## Ver también

- Justificación de negocio: [[12_cumplimiento_asfi]]
- Diagramas: `docs/entidades/12_cumplimiento_asfi.puml`
- Índice: [[_Entidades]] · [[Index]]
