---
tags:
  - entidad
  - modulo/10-billetera-custodia-y-dinero-electronico
tabla: salidas_de_persona
clase: SalidasDePersona
modulo: "10 — Billetera, Custodia y Dinero Electrónico"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 7
fk_salientes: 0
fk_entrantes: 0
append_only: false
---

# `salidas_de_persona`

> Módulo [[10_billetera_custodia|10 — Billetera, Custodia y Dinero Electrónico]] · clase `SalidasDePersona` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `usuario_id` | UUID | UQ, IDX | no | UQ+origen, IDX |
| `origen` | VARCHAR(12) | — | no | CK |
| `habilitadas` | BOOLEAN | — | no | — |
| `decidida_en` | TIMESTAMPTZ | — | no | — |
| `actualizada_en` | TIMESTAMPTZ | — | no | — |
| `plazo_decidido_en` | TIMESTAMPTZ | — | sí | NULL |

## Notas del modelo

> Si una persona puede sacar dinero de sus billeteras. Es de
> la persona y no de la cuenta: vale tambien para la que se
> abra despues. Sin fila, puede. No dice por que no, y la
> persona no la ve; lo que le entra, entra.

## Ver también

- Justificación de negocio: [[10_billetera_custodia]]
- Diagramas: `docs/entidades/10_billetera_custodia.puml`
- Índice: [[_Entidades]] · [[Index]]
