---
tags:
  - entidad
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
tabla: control_de_personas
clase: ControlDePersonas
modulo: "12 — Cumplimiento Regulatorio y Consumidor Financiero"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 10
fk_salientes: 2
fk_entrantes: 0
append_only: false
---

# `control_de_personas`

> Módulo [[12_cumplimiento_asfi|12 — Cumplimiento Regulatorio y Consumidor Financiero]] · clase `ControlDePersonas` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `encendido` | BOOLEAN | — | no | — |
| `exigido` | BOOLEAN | — | no | — |
| `modo` | VARCHAR(12) | — | no | CK |
| `encendido_desde` | TIMESTAMPTZ | — | sí | NULL |
| `propuesto_por` | UUID | FK | sí | FK, NULL |
| `propuesto_en` | TIMESTAMPTZ | — | sí | NULL |
| `aprobado_por` | UUID | FK | sí | FK, NULL |
| `aprobado_en` | TIMESTAMPTZ | — | sí | NULL |
| `actualizado_en` | TIMESTAMPTZ | — | no | — |

## Notas del modelo

> Si se criba a las personas y con que efecto. Una sola fila.
> SOLO_CUENTA: a quien ya operaba no se lo frena; se ve cuantos
> coinciden. APLICA exige dos personas y no vuelve atras
> (R-UIF-25). exigido: ambiente donde no puede estar apagado.

## Ver también

- Justificación de negocio: [[12_cumplimiento_asfi]]
- Diagramas: `docs/entidades/12_cumplimiento_asfi.puml`
- Índice: [[_Entidades]] · [[Index]]
