---
tags:
  - relacion
  - fk
  - modulo/05-notificaciones-y-comunicaciones
origen: cambio_proveedor
columna: proveedor_id
destino: proveedor_mensajeria
modulo_origen: "05"
modulo_destino: "05"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# cambio_proveedor.proveedor_id → proveedor_mensajeria

> **[[cambio_proveedor]]** `.proveedor_id` → **[[proveedor_mensajeria]]**

| | |
| --- | --- |
| Entidad origen | [[cambio_proveedor]] (módulo 05) |
| Entidad destino | [[proveedor_mensajeria]] (módulo 05) |
| Columna | `proveedor_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "se cambia con" |

## Ver también

- [[05_notificaciones]] — justificación de negocio del origen
- [[05_notificaciones]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
