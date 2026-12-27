---
tags:
  - entidad
  - modulo/09-auditoria-reportes-y-cumplimiento
tabla: indicador_publicado
clase: IndicadorPublicado
modulo: "09 — Auditoría, Reportes y Cumplimiento"
clave_primaria: [id]
columnas: 8
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `indicador_publicado`

> Módulo [[09_auditoria_reportes|09 — Auditoría, Reportes y Cumplimiento]] · clase `IndicadorPublicado`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `definicion_indicador_id` | UUID | FK IDX | no | FK, IDX |
| `codigo` | VARCHAR(40) | UQ | no | UQ+unidad+periodo |
| `unidad` | VARCHAR(15) | — | no | — |
| `periodo` | VARCHAR(10) | — | no | — |
| `valor` | DECIMAL(16,4) | — | no | — |
| `casos` | INTEGER | — | no | — |
| `publicado_en` | TIMESTAMPTZ | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `definicion_indicador_id` | [[definicion_indicador]] | 09 | no | [[indicador_publicado.definicion_indicador_id → definicion_indicador]] |

## Entidades vecinas

[[definicion_indicador]]

## Notas del modelo

> Lo que ven las areas de un indicador con minimo de personas: UNA publicacion por mes, una
> semana despues del cierre, y la del anio, que es la suma de los meses ya publicados.
> 
> Una sola fila por indicador, unidad y periodo, y APPEND-ONLY: que lo publicado no cambie lo
> garantiza la base. Un reverso tardio cuenta en el mes en que ocurre (ADR-098).

## Ver también

- Justificación de negocio: [[09_auditoria_reportes]]
- Diagramas: `docs/entidades/09_auditoria_reportes.puml`
- Índice: [[_Entidades]] · [[Index]]
