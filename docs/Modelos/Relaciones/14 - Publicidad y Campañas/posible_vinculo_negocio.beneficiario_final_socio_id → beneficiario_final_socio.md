---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
origen: posible_vinculo_negocio
columna: beneficiario_final_socio_id
destino: beneficiario_final_socio
modulo_origen: "14"
modulo_destino: "14"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# posible_vinculo_negocio.beneficiario_final_socio_id → beneficiario_final_socio

> **[[posible_vinculo_negocio]]** `.beneficiario_final_socio_id` → **[[beneficiario_final_socio]]**

| | |
| --- | --- |
| Entidad origen | [[posible_vinculo_negocio]] (módulo 14) |
| Entidad destino | [[beneficiario_final_socio]] (módulo 14) |
| Columna | `beneficiario_final_socio_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "se parece a" |

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[14_publicidad_campanas]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
