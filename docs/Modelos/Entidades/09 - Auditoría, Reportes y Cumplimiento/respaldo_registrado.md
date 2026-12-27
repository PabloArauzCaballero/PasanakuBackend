---
tags:
  - entidad
  - modulo/09-auditoria-reportes-y-cumplimiento
tabla: respaldo_registrado
clase: RespaldoRegistrado
modulo: "09 — Auditoría, Reportes y Cumplimiento"
clave_primaria: [id]
columnas: 11
fk_salientes: 0
fk_entrantes: 0
append_only: false
---

# `respaldo_registrado`

> Módulo [[09_auditoria_reportes|09 — Auditoría, Reportes y Cumplimiento]] · clase `RespaldoRegistrado`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `clave_evento` | VARCHAR(120) | UQ | no | UQ |
| `tipo` | VARCHAR(25) | — | no | CK |
| `origen` | VARCHAR(60) | — | no | — |
| `archivo` | VARCHAR(200) | — | no | — |
| `tamano_bytes` | BIGINT | — | no | CK: >= 0 |
| `sha256` | CHAR(64) | IDX | no | IDX |
| `resultado` | VARCHAR(10) | — | no | CK |
| `ocurrido_en` | TIMESTAMPTZ | IDX | no | IDX |
| `registrado_por` | VARCHAR(120) | — | no | — |
| `registrado_en` | TIMESTAMPTZ | — | no | — |

## Notas del modelo

> Append-only. Un respaldo y una restauracion
> probada son hechos: se registran, no se editan.
> La ultima restauracion probada de un respaldo
> se deriva por sha256, no se guarda en su fila.

## Ver también

- Justificación de negocio: [[09_auditoria_reportes]]
- Diagramas: `docs/entidades/09_auditoria_reportes.puml`
- Índice: [[_Entidades]] · [[Index]]
