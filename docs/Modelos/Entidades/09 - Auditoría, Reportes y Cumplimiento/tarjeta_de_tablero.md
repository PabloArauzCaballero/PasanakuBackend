---
tags:
  - entidad
  - modulo/09-auditoria-reportes-y-cumplimiento
tabla: tarjeta_de_tablero
clase: TarjetaDeTablero
modulo: "09 — Auditoría, Reportes y Cumplimiento"
clave_primaria: [id]
columnas: 5
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `tarjeta_de_tablero`

> Módulo [[09_auditoria_reportes|09 — Auditoría, Reportes y Cumplimiento]] · clase `TarjetaDeTablero`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `tablero_id` | UUID | FK UQ | no | FK, UQ+codigo |
| `orden` | SMALLINT | — | no | — |
| `codigo` | VARCHAR(40) | — | no | — |
| `forma` | VARCHAR(10) | — | no | CK |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `tablero_id` | [[tablero]] | 09 | no | [[tarjeta_de_tablero.tablero_id → tablero]] |

## Entidades vecinas

[[tablero]]

## Ver también

- Justificación de negocio: [[09_auditoria_reportes]]
- Diagramas: `docs/entidades/09_auditoria_reportes.puml`
- Índice: [[_Entidades]] · [[Index]]
