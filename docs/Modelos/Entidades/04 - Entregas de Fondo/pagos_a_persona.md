---
tags:
  - entidad
  - modulo/04-entregas-de-fondo
tabla: pagos_a_persona
clase: PagosAPersona
modulo: "04 — Entregas de Fondo"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 6
fk_salientes: 0
fk_entrantes: 0
append_only: false
---

# `pagos_a_persona`

> Módulo [[04_entregas_fondo|04 — Entregas de Fondo]] · clase `PagosAPersona` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `usuario_id` | UUID | UQ, IDX | no | UQ+origen, IDX |
| `origen` | VARCHAR(12) | — | no | CK |
| `habilitados` | BOOLEAN | — | no | — |
| `decidida_en` | TIMESTAMPTZ | — | no | — |
| `actualizada_en` | TIMESTAMPTZ | — | no | — |

## Notas del modelo

> Si a una persona se le puede ordenar un pago. Sin fila, se
> puede. Mientras no, el pozo que le toca espera con su dinero
> reservado. No dice por que no, y nadie que opere la ve.

## Ver también

- Justificación de negocio: [[04_entregas_fondo]]
- Diagramas: `docs/entidades/04_entregas_fondo.puml`
- Índice: [[_Entidades]] · [[Index]]
