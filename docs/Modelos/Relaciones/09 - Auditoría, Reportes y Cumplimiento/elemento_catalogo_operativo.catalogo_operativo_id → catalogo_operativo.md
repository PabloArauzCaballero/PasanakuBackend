---
tags:
  - relacion
  - fk
  - modulo/09-auditoria-reportes-y-cumplimiento
origen: elemento_catalogo_operativo
columna: catalogo_operativo_id
destino: catalogo_operativo
modulo_origen: "09"
modulo_destino: "09"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# elemento_catalogo_operativo.catalogo_operativo_id → catalogo_operativo

> **[[elemento_catalogo_operativo]]** `.catalogo_operativo_id` → **[[catalogo_operativo]]**

| | |
| --- | --- |
| Entidad origen | [[elemento_catalogo_operativo]] (módulo 09) |
| Entidad destino | [[catalogo_operativo]] (módulo 09) |
| Columna | `catalogo_operativo_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "agrupa" |

## Ver también

- [[09_auditoria_reportes]] — justificación de negocio del origen
- [[09_auditoria_reportes]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
