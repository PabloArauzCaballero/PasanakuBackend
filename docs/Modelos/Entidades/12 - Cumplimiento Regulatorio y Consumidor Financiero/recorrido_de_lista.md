---
tags:
  - entidad
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
tabla: recorrido_de_lista
clase: RecorridoDeLista
modulo: "12 — Cumplimiento Regulatorio y Consumidor Financiero"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 6
fk_salientes: 0
fk_entrantes: 0
append_only: false
---

# `recorrido_de_lista`

> Módulo [[12_cumplimiento_asfi|12 — Cumplimiento Regulatorio y Consumidor Financiero]] · clase `RecorridoDeLista` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `versiones_listas` | VARCHAR(200) | UQ | no | UQ |
| `ultimo_usuario_id` | UUID | — | sí | NULL |
| `personas` | INTEGER | — | no | CK: >= 0 |
| `empezado_en` | TIMESTAMPTZ | — | no | — |
| `terminado_en` | TIMESTAMPTZ | — | sí | NULL |

## Notas del modelo

> El avance de volver a cribar a todas las personas con una
> version de listas. Retoma desde ultimo_usuario_id. Sin
> terminado_en, el recorrido esta a medias (ALR-08).

## Ver también

- Justificación de negocio: [[12_cumplimiento_asfi]]
- Diagramas: `docs/entidades/12_cumplimiento_asfi.puml`
- Índice: [[_Entidades]] · [[Index]]
