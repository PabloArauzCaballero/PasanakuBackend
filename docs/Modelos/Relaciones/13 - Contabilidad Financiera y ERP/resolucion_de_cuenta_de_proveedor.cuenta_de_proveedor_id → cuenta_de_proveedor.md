---
tags:
  - relacion
  - fk
  - modulo/13-contabilidad-financiera-y-erp
origen: resolucion_de_cuenta_de_proveedor
columna: cuenta_de_proveedor_id
destino: cuenta_de_proveedor
modulo_origen: "13"
modulo_destino: "13"
cross_modulo: false
opcional: false
cardinalidad: "uno a uno opcional"
---

# resolucion_de_cuenta_de_proveedor.cuenta_de_proveedor_id → cuenta_de_proveedor

> **[[resolucion_de_cuenta_de_proveedor]]** `.cuenta_de_proveedor_id` → **[[cuenta_de_proveedor]]**

| | |
| --- | --- |
| Entidad origen | [[resolucion_de_cuenta_de_proveedor]] (módulo 13) |
| Entidad destino | [[cuenta_de_proveedor]] (módulo 13) |
| Columna | `cuenta_de_proveedor_id` — UUID |
| Cardinalidad | uno a uno opcional |
| Obligatoria | sí |
| Uno a uno | sí (columna UNIQUE) |
| Cruza módulos | no |
| Semántica | "la confirma" |

## Ver también

- [[13_contabilidad_erp]] — justificación de negocio del origen
- [[13_contabilidad_erp]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
