---
tags:
  - relacion
  - fk
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
origen: formulario_medido_de_nuevo_uif
columna: registro_operacion_id
destino: registro_operacion_relevante
modulo_origen: "12"
modulo_destino: "12"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# formulario_medido_de_nuevo_uif.registro_operacion_id → registro_operacion_relevante

> **[[formulario_medido_de_nuevo_uif]]** `.registro_operacion_id` → **[[registro_operacion_relevante]]**

| | |
| --- | --- |
| Entidad origen | [[formulario_medido_de_nuevo_uif]] (módulo 12) |
| Entidad destino | [[registro_operacion_relevante]] (módulo 12) |
| Columna | `registro_operacion_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "se midio de nuevo en" |

## Ver también

- [[12_cumplimiento_asfi]] — justificación de negocio del origen
- [[12_cumplimiento_asfi]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
