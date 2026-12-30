---
tags:
  - relacion
  - fk
  - modulo/01-identidad-usuarios-y-seguridad
origen: revision_de_acceso
columna: revisada_por
destino: usuario
modulo_origen: "01"
modulo_destino: "01"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# revision_de_acceso.revisada_por → usuario

> **[[revision_de_acceso]]** `.revisada_por` → **[[usuario]]**

| | |
| --- | --- |
| Entidad origen | [[revision_de_acceso]] (módulo 01) |
| Entidad destino | [[usuario]] (módulo 01) |
| Columna | `revisada_por` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "revisa" |

## Ver también

- [[01_identidad_usuarios]] — justificación de negocio del origen
- [[01_identidad_usuarios]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
