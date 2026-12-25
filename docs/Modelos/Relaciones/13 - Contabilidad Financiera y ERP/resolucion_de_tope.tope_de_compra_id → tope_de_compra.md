---
tags:
  - relacion
  - fk
  - modulo/13-contabilidad-financiera-y-erp
origen: resolucion_de_tope
columna: tope_de_compra_id
destino: tope_de_compra
modulo_origen: "13"
modulo_destino: "13"
cross_modulo: false
opcional: false
cardinalidad: "uno a uno opcional"
---

# resolucion_de_tope.tope_de_compra_id → tope_de_compra

> **[[resolucion_de_tope]]** `.tope_de_compra_id` → **[[tope_de_compra]]**

| | |
| --- | --- |
| Entidad origen | [[resolucion_de_tope]] (módulo 13) |
| Entidad destino | [[tope_de_compra]] (módulo 13) |
| Columna | `tope_de_compra_id` — UUID |
| Cardinalidad | uno a uno opcional |
| Obligatoria | sí |
| Uno a uno | sí (columna UNIQUE) |
| Cruza módulos | no |
| Semántica | "lo confirma" |

## Ver también

- [[13_contabilidad_erp]] — justificación de negocio del origen
- [[13_contabilidad_erp]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
