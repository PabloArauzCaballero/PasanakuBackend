---
tags:
  - relacion
  - fk
  - modulo/09-auditoria-reportes-y-cumplimiento
origen: tarjeta_de_tablero
columna: tablero_id
destino: tablero
modulo_origen: "09"
modulo_destino: "09"
cross_modulo: false
opcional: false
cardinalidad: "no declarada en el diagrama"
---

# tarjeta_de_tablero.tablero_id → tablero

> **[[tarjeta_de_tablero]]** `.tablero_id` → **[[tablero]]**

| | |
| --- | --- |
| Entidad origen | [[tarjeta_de_tablero]] (módulo 09) |
| Entidad destino | [[tablero]] (módulo 09) |
| Columna | `tablero_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | sí |
| Uno a uno | sí (columna UNIQUE) |
| Cruza módulos | no |

## Ver también

- [[09_auditoria_reportes]] — justificación de negocio del origen
- [[09_auditoria_reportes]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
