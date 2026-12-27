---
tags:
  - relacion
  - fk
  - modulo/13-contabilidad-financiera-y-erp
origen: ejecucion_presupuestaria
columna: partida_presupuestaria_id
destino: partida_presupuestaria
modulo_origen: "13"
modulo_destino: "13"
cross_modulo: false
opcional: false
cardinalidad: "no declarada en el diagrama"
---

# ejecucion_presupuestaria.partida_presupuestaria_id → partida_presupuestaria

> **[[ejecucion_presupuestaria]]** `.partida_presupuestaria_id` → **[[partida_presupuestaria]]**

| | |
| --- | --- |
| Entidad origen | [[ejecucion_presupuestaria]] (módulo 13) |
| Entidad destino | [[partida_presupuestaria]] (módulo 13) |
| Columna | `partida_presupuestaria_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |

## Ver también

- [[13_contabilidad_erp]] — justificación de negocio del origen
- [[13_contabilidad_erp]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
