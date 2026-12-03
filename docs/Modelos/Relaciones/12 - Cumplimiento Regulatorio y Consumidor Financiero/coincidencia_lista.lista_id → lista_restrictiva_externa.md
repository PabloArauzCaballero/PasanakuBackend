---
tags:
  - relacion
  - fk
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
origen: coincidencia_lista
columna: lista_id
destino: lista_restrictiva_externa
modulo_origen: "12"
modulo_destino: "12"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# coincidencia_lista.lista_id → lista_restrictiva_externa

> **[[coincidencia_lista]]** `.lista_id` → **[[lista_restrictiva_externa]]**

| | |
| --- | --- |
| Entidad origen | [[coincidencia_lista]] (módulo 12) |
| Entidad destino | [[lista_restrictiva_externa]] (módulo 12) |
| Columna | `lista_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "coincide en" |

## Ver también

- [[12_cumplimiento_asfi]] — justificación de negocio del origen
- [[12_cumplimiento_asfi]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
