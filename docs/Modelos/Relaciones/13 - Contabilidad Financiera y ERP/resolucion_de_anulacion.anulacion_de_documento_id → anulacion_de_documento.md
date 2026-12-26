---
tags:
  - relacion
  - fk
  - modulo/13-contabilidad-financiera-y-erp
origen: resolucion_de_anulacion
columna: anulacion_de_documento_id
destino: anulacion_de_documento
modulo_origen: "13"
modulo_destino: "13"
cross_modulo: false
opcional: false
cardinalidad: "no declarada en el diagrama"
---

# resolucion_de_anulacion.anulacion_de_documento_id → anulacion_de_documento

> **[[resolucion_de_anulacion]]** `.anulacion_de_documento_id` → **[[anulacion_de_documento]]**

| | |
| --- | --- |
| Entidad origen | [[resolucion_de_anulacion]] (módulo 13) |
| Entidad destino | [[anulacion_de_documento]] (módulo 13) |
| Columna | `anulacion_de_documento_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | sí |
| Uno a uno | sí (columna UNIQUE) |
| Cruza módulos | no |

## Ver también

- [[13_contabilidad_erp]] — justificación de negocio del origen
- [[13_contabilidad_erp]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
