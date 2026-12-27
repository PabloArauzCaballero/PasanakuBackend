---
tags:
  - entidad
  - modulo/09-auditoria-reportes-y-cumplimiento
tabla: indicador_sin_valor
clase: IndicadorSinValor
modulo: "09 — Auditoría, Reportes y Cumplimiento"
clave_primaria: [id]
columnas: 7
fk_salientes: 0
fk_entrantes: 0
append_only: false
---

# `indicador_sin_valor`

> Módulo [[09_auditoria_reportes|09 — Auditoría, Reportes y Cumplimiento]] · clase `IndicadorSinValor`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `codigo` | VARCHAR(40) | UQ | no | UQ+periodo+unidad |
| `periodo` | VARCHAR(10) | — | no | — |
| `unidad` | VARCHAR(15) | — | sí | NULL |
| `motivo` | VARCHAR(25) | — | no | CK |
| `reconstruible` | BOOLEAN | — | no | — |
| `calculado_en` | TIMESTAMPTZ | — | no | — |

## Notas del modelo

> Un hueco con su explicacion. `indicador_kpi` no admite un valor nulo, y un cero
> diria que se midio y dio nada. Manda lo calculado mas tarde: si despues llega el valor,
> manda el valor; si se reversaron todas las operaciones de un dia ya publicado, el hueco
> retira el importe (`reconstruible`), sin borrar la fila. Por eso esta tabla se actualiza
> y la otra no.
> 
> `unidad` es la moneda cuando el hueco es de una sola; vacia vale para todas.

## Ver también

- Justificación de negocio: [[09_auditoria_reportes]]
- Diagramas: `docs/entidades/09_auditoria_reportes.puml`
- Índice: [[_Entidades]] · [[Index]]
