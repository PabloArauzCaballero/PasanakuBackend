---
tags:
  - relacion
  - fk
  - modulo/08-garantia-incumplimiento-cobranza-y-sanciones
origen: decision_de_anulacion
columna: propuesta_de_anulacion_id
destino: propuesta_de_anulacion
modulo_origen: "08"
modulo_destino: "08"
cross_modulo: false
opcional: false
cardinalidad: "uno a uno opcional"
---

# decision_de_anulacion.propuesta_de_anulacion_id → propuesta_de_anulacion

> **[[decision_de_anulacion]]** `.propuesta_de_anulacion_id` → **[[propuesta_de_anulacion]]**

| | |
| --- | --- |
| Entidad origen | [[decision_de_anulacion]] (módulo 08) |
| Entidad destino | [[propuesta_de_anulacion]] (módulo 08) |
| Columna | `propuesta_de_anulacion_id` — UUID |
| Cardinalidad | uno a uno opcional |
| Obligatoria | sí |
| Uno a uno | sí (columna UNIQUE) |
| Cruza módulos | no |
| Semántica | "se decide" |

## Ver también

- [[08_garantia_incumplimiento]] — justificación de negocio del origen
- [[08_garantia_incumplimiento]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
