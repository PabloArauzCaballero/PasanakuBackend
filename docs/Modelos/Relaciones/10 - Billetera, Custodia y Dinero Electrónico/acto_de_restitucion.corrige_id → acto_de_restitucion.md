---
tags:
  - relacion
  - fk
  - modulo/10-billetera-custodia-y-dinero-electronico
origen: acto_de_restitucion
columna: corrige_id
destino: acto_de_restitucion
modulo_origen: "10"
modulo_destino: "10"
cross_modulo: false
opcional: true
cardinalidad: "no declarada en el diagrama"
---

# acto_de_restitucion.corrige_id → acto_de_restitucion

> **[[acto_de_restitucion]]** `.corrige_id` → **[[acto_de_restitucion]]**

| | |
| --- | --- |
| Entidad origen | [[acto_de_restitucion]] (módulo 10) |
| Entidad destino | [[acto_de_restitucion]] (módulo 10) |
| Columna | `corrige_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | no (admite NULL) |
| Uno a uno | no |
| Cruza módulos | no |

> [!note] Opcional
> La columna admite `NULL`: la relación puede no existir. Conviene revisar en la ficha de negocio qué significa su ausencia.

## Ver también

- [[10_billetera_custodia]] — justificación de negocio del origen
- [[10_billetera_custodia]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
