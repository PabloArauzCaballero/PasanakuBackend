---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
origen: importacion_catalogo
columna: socio_comercial_id
destino: socio_comercial
modulo_origen: "14"
modulo_destino: "14"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# importacion_catalogo.socio_comercial_id → socio_comercial

> **[[importacion_catalogo]]** `.socio_comercial_id` → **[[socio_comercial]]**

| | |
| --- | --- |
| Entidad origen | [[importacion_catalogo]] (módulo 14) |
| Entidad destino | [[socio_comercial]] (módulo 14) |
| Columna | `socio_comercial_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "carga" |

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[14_publicidad_campanas]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
