---
tags:
  - relacion
  - fk
  - modulo/09-auditoria-reportes-y-cumplimiento
origen: sesion_error_cliente
columna: grupo_error_cliente_id
destino: grupo_error_cliente
modulo_origen: "09"
modulo_destino: "09"
cross_modulo: false
opcional: false
cardinalidad: "no declarada en el diagrama"
---

# sesion_error_cliente.grupo_error_cliente_id → grupo_error_cliente

> **[[sesion_error_cliente]]** `.grupo_error_cliente_id` → **[[grupo_error_cliente]]**

| | |
| --- | --- |
| Entidad origen | [[sesion_error_cliente]] (módulo 09) |
| Entidad destino | [[grupo_error_cliente]] (módulo 09) |
| Columna | `grupo_error_cliente_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | sí |
| Uno a uno | sí (columna UNIQUE) |
| Cruza módulos | no |

## Ver también

- [[09_auditoria_reportes]] — justificación de negocio del origen
- [[09_auditoria_reportes]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
