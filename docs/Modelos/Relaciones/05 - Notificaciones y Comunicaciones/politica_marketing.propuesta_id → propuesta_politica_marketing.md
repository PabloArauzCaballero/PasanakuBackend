---
tags:
  - relacion
  - fk
  - modulo/05-notificaciones-y-comunicaciones
origen: politica_marketing
columna: propuesta_id
destino: propuesta_politica_marketing
modulo_origen: "05"
modulo_destino: "05"
cross_modulo: false
opcional: true
cardinalidad: "no declarada en el diagrama"
---

# politica_marketing.propuesta_id → propuesta_politica_marketing

> **[[politica_marketing]]** `.propuesta_id` → **[[propuesta_politica_marketing]]**

| | |
| --- | --- |
| Entidad origen | [[politica_marketing]] (módulo 05) |
| Entidad destino | [[propuesta_politica_marketing]] (módulo 05) |
| Columna | `propuesta_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | no (admite NULL) |
| Uno a uno | sí (columna UNIQUE) |
| Cruza módulos | no |

> [!note] Opcional
> La columna admite `NULL`: la relación puede no existir. Conviene revisar en la ficha de negocio qué significa su ausencia.

## Ver también

- [[05_notificaciones]] — justificación de negocio del origen
- [[_Relaciones]] · [[Index]]
