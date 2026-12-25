---
tags:
  - relacion
  - fk
  - modulo/01-identidad-usuarios-y-seguridad
origen: par_incompatible
columna: permiso_a_id
destino: sin-resolver
modulo_origen: "01"
modulo_destino: "—"
cross_modulo: false
opcional: false
cardinalidad: "no declarada en el diagrama"
---

# par_incompatible.permiso_a_id → SIN_RESOLVER

> **[[par_incompatible]]** `.permiso_a_id` → **sin resolver**

| | |
| --- | --- |
| Entidad origen | [[par_incompatible]] (módulo 01) |
| Entidad destino | *sin resolver* |
| Columna | `permiso_a_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |

## Ver también

- [[01_identidad_usuarios]] — justificación de negocio del origen
- [[_Relaciones]] · [[Index]]
