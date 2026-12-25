---
tags:
  - entidad
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
  - append-only
tabla: formulario_medido_de_nuevo_uif
clase: FormularioMedidoDeNuevoUif
modulo: "12 — Cumplimiento Regulatorio y Consumidor Financiero"
clave_primaria: [id]
columnas: 6
fk_salientes: 1
fk_entrantes: 0
append_only: true
---

# `formulario_medido_de_nuevo_uif`

> Módulo [[12_cumplimiento_asfi|12 — Cumplimiento Regulatorio y Consumidor Financiero]] · clase `FormularioMedidoDeNuevoUif` · **append-only** (sin `UPDATE`/`DELETE`)

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `registro_operacion_id` | UUID | FK IDX | no | FK, IDX |
| `ventana_desde` | DATE | — | sí | NULL |
| `usd_medido` | DECIMAL(16,2) | — | no | CK: >= 0 |
| `alcanza` | BOOLEAN | — | no | — |
| `medido_en` | TIMESTAMPTZ | IDX | no | IDX |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ix_formnuevo_ultima` | INDEX | expresión |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `registro_operacion_id` | [[registro_operacion_relevante]] | 12 | no | [[formulario_medido_de_nuevo_uif.registro_operacion_id → registro_operacion_relevante]] |

## Entidades vecinas

[[registro_operacion_relevante]]

## Ver también

- Justificación de negocio: [[12_cumplimiento_asfi]]
- Diagramas: `docs/entidades/12_cumplimiento_asfi.puml`
- Índice: [[_Entidades]] · [[Index]]
