---
tags:
  - relacion
  - fk
  - modulo/13-contabilidad-financiera-y-erp
origen: ejecucion_presupuestaria
columna: factura_proveedor_id
destino: factura_proveedor
modulo_origen: "13"
modulo_destino: "13"
cross_modulo: false
opcional: false
cardinalidad: "no declarada en el diagrama"
---

# ejecucion_presupuestaria.factura_proveedor_id → factura_proveedor

> **[[ejecucion_presupuestaria]]** `.factura_proveedor_id` → **[[factura_proveedor]]**

| | |
| --- | --- |
| Entidad origen | [[ejecucion_presupuestaria]] (módulo 13) |
| Entidad destino | [[factura_proveedor]] (módulo 13) |
| Columna | `factura_proveedor_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |

## Ver también

- [[13_contabilidad_erp]] — justificación de negocio del origen
- [[13_contabilidad_erp]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
