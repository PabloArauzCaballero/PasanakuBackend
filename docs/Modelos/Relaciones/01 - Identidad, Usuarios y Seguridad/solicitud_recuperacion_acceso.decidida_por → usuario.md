---
tags:
  - relacion
  - fk
  - modulo/01-identidad-usuarios-y-seguridad
origen: solicitud_recuperacion_acceso
columna: decidida_por
destino: usuario
modulo_origen: "01"
modulo_destino: "01"
cross_modulo: false
opcional: true
cardinalidad: "uno a muchos (0..N)"
---

# solicitud_recuperacion_acceso.decidida_por → usuario

> **[[solicitud_recuperacion_acceso]]** `.decidida_por` → **[[usuario]]**

| | |
| --- | --- |
| Entidad origen | [[solicitud_recuperacion_acceso]] (módulo 01) |
| Entidad destino | [[usuario]] (módulo 01) |
| Columna | `decidida_por` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | no (admite NULL) |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "pide recuperar su acceso" |

> [!note] Opcional
> La columna admite `NULL`: la relación puede no existir. Conviene revisar en la ficha de negocio qué significa su ausencia.

## Ver también

- [[01_identidad_usuarios]] — justificación de negocio del origen
- [[01_identidad_usuarios]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
