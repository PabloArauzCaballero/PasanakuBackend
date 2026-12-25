---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
origen: compra_a_aliado
columna: socio_comercial_id
destino: socio_comercial
modulo_origen: "14"
modulo_destino: "14"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# compra_a_aliado.socio_comercial_id → socio_comercial

> **[[compra_a_aliado]]** `.socio_comercial_id` → **[[socio_comercial]]**

| | |
| --- | --- |
| Entidad origen | [[compra_a_aliado]] (módulo 14) |
| Entidad destino | [[socio_comercial]] (módulo 14) |
| Columna | `socio_comercial_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "cobra" |

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[14_publicidad_campanas]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
