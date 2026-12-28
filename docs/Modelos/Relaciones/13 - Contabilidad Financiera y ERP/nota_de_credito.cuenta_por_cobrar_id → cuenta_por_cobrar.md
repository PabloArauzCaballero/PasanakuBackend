---
tags:
  - relacion
  - fk
  - modulo/13-contabilidad-financiera-y-erp
origen: nota_de_credito
columna: cuenta_por_cobrar_id
destino: cuenta_por_cobrar
modulo_origen: "13"
modulo_destino: "13"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (0..N)"
---

# nota_de_credito.cuenta_por_cobrar_id → cuenta_por_cobrar

> **[[nota_de_credito]]** `.cuenta_por_cobrar_id` → **[[cuenta_por_cobrar]]**

| | |
| --- | --- |
| Entidad origen | [[nota_de_credito]] (módulo 13) |
| Entidad destino | [[cuenta_por_cobrar]] (módulo 13) |
| Columna | `cuenta_por_cobrar_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "se corrige con" |

## Ver también

- [[13_contabilidad_erp]] — justificación de negocio del origen
- [[13_contabilidad_erp]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
