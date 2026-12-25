---
tags:
  - relacion
  - fk
  - modulo/02-grupos-cupos-turnos-y-gobernanza
origen: calificacion_turno
columna: cupo_id
destino: cupo
modulo_origen: "02"
modulo_destino: "02"
cross_modulo: false
opcional: false
cardinalidad: "no declarada en el diagrama"
---

# calificacion_turno.cupo_id → cupo

> **[[calificacion_turno]]** `.cupo_id` → **[[cupo]]**

| | |
| --- | --- |
| Entidad origen | [[calificacion_turno]] (módulo 02) |
| Entidad destino | [[cupo]] (módulo 02) |
| Columna | `cupo_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |

## Ver también

- [[02_grupos_turnos]] — justificación de negocio del origen
- [[02_grupos_turnos]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
