---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
origen: denuncia_resena
columna: resena_compra_id
destino: resena_compra
modulo_origen: "14"
modulo_destino: "14"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# denuncia_resena.resena_compra_id → resena_compra

> **[[denuncia_resena]]** `.resena_compra_id` → **[[resena_compra]]**

| | |
| --- | --- |
| Entidad origen | [[denuncia_resena]] (módulo 14) |
| Entidad destino | [[resena_compra]] (módulo 14) |
| Columna | `resena_compra_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "se denuncia en" |

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[14_publicidad_campanas]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
