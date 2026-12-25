---
tags:
  - relacion
  - fk
  - modulo/11-tarifas-comisiones-impuestos-y-facturacion
origen: cotizacion_manual
columna: corrige_id
destino: cotizacion_manual
modulo_origen: "11"
modulo_destino: "11"
cross_modulo: false
opcional: true
cardinalidad: "no declarada en el diagrama"
---

# cotizacion_manual.corrige_id → cotizacion_manual

> **[[cotizacion_manual]]** `.corrige_id` → **[[cotizacion_manual]]**

| | |
| --- | --- |
| Entidad origen | [[cotizacion_manual]] (módulo 11) |
| Entidad destino | [[cotizacion_manual]] (módulo 11) |
| Columna | `corrige_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | no (admite NULL) |
| Uno a uno | no |
| Cruza módulos | no |

> [!note] Opcional
> La columna admite `NULL`: la relación puede no existir. Conviene revisar en la ficha de negocio qué significa su ausencia.

## Ver también

- [[11_tarifas_comisiones]] — justificación de negocio del origen
- [[11_tarifas_comisiones]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
