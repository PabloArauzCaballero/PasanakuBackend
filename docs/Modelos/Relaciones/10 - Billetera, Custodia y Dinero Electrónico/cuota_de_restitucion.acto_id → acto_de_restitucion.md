---
tags:
  - relacion
  - fk
  - modulo/10-billetera-custodia-y-dinero-electronico
origen: cuota_de_restitucion
columna: acto_id
destino: acto_de_restitucion
modulo_origen: "10"
modulo_destino: "10"
cross_modulo: false
opcional: false
cardinalidad: "no declarada en el diagrama"
---

# cuota_de_restitucion.acto_id → acto_de_restitucion

> **[[cuota_de_restitucion]]** `.acto_id` → **[[acto_de_restitucion]]**

| | |
| --- | --- |
| Entidad origen | [[cuota_de_restitucion]] (módulo 10) |
| Entidad destino | [[acto_de_restitucion]] (módulo 10) |
| Columna | `acto_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | sí |
| Uno a uno | sí (columna UNIQUE) |
| Cruza módulos | no |

## Ver también

- [[10_billetera_custodia]] — justificación de negocio del origen
- [[10_billetera_custodia]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
