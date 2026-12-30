---
tags:
  - relacion
  - fk
  - modulo/10-billetera-custodia-y-dinero-electronico
origen: acto_de_restitucion
columna: reverso_transaccion_id
destino: reverso_transaccion
modulo_origen: "10"
modulo_destino: "10"
cross_modulo: false
opcional: false
cardinalidad: "no declarada en el diagrama"
---

# acto_de_restitucion.reverso_transaccion_id → reverso_transaccion

> **[[acto_de_restitucion]]** `.reverso_transaccion_id` → **[[reverso_transaccion]]**

| | |
| --- | --- |
| Entidad origen | [[acto_de_restitucion]] (módulo 10) |
| Entidad destino | [[reverso_transaccion]] (módulo 10) |
| Columna | `reverso_transaccion_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |

## Ver también

- [[10_billetera_custodia]] — justificación de negocio del origen
- [[10_billetera_custodia]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
