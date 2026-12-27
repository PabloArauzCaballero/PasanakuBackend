---
tags:
  - relacion
  - fk
  - modulo/05-notificaciones-y-comunicaciones
  - cross-modulo
origen: politica_marketing
columna: propuesta_id
destino: propuesta_grupo
modulo_origen: "05"
modulo_destino: "02"
cross_modulo: true
opcional: true
cardinalidad: "no declarada en el diagrama"
---

# politica_marketing.propuesta_id → propuesta_grupo

> **[[politica_marketing]]** `.propuesta_id` → **[[propuesta_grupo]]**

| | |
| --- | --- |
| Entidad origen | [[politica_marketing]] (módulo 05) |
| Entidad destino | [[propuesta_grupo]] (módulo 02) |
| Columna | `propuesta_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | no (admite NULL) |
| Uno a uno | sí (columna UNIQUE) |
| Cruza módulos | sí ↗ |

> [!info] Referencia entre módulos
> Esta FK conecta el módulo 05 con el 02. En los diagramas se documenta en notas al pie y, cuando es polimórfica, se valida por aplicación o trigger en lugar de con una FK física.

> [!note] Opcional
> La columna admite `NULL`: la relación puede no existir. Conviene revisar en la ficha de negocio qué significa su ausencia.

## Ver también

- [[05_notificaciones]] — justificación de negocio del origen
- [[02_grupos_turnos]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
