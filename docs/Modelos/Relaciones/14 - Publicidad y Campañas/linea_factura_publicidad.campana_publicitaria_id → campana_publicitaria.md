---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
origen: linea_factura_publicidad
columna: campana_publicitaria_id
destino: campana_publicitaria
modulo_origen: "14"
modulo_destino: "14"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# linea_factura_publicidad.campana_publicitaria_id → campana_publicitaria

> **[[linea_factura_publicidad]]** `.campana_publicitaria_id` → **[[campana_publicitaria]]**

| | |
| --- | --- |
| Entidad origen | [[linea_factura_publicidad]] (módulo 14) |
| Entidad destino | [[campana_publicitaria]] (módulo 14) |
| Columna | `campana_publicitaria_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "se cobra en" |

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[14_publicidad_campanas]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
