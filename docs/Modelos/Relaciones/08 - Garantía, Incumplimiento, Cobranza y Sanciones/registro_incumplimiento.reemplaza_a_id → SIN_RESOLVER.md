---
tags:
  - relacion
  - fk
  - modulo/08-garantia-incumplimiento-cobranza-y-sanciones
origen: registro_incumplimiento
columna: reemplaza_a_id
destino: sin-resolver
modulo_origen: "08"
modulo_destino: "—"
cross_modulo: false
opcional: true
cardinalidad: "no declarada en el diagrama"
---

# registro_incumplimiento.reemplaza_a_id → SIN_RESOLVER

> **[[registro_incumplimiento]]** `.reemplaza_a_id` → **sin resolver**

| | |
| --- | --- |
| Entidad origen | [[registro_incumplimiento]] (módulo 08) |
| Entidad destino | *sin resolver* |
| Columna | `reemplaza_a_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | no (admite NULL) |
| Uno a uno | sí (columna UNIQUE) |
| Cruza módulos | no |

> [!note] Opcional
> La columna admite `NULL`: la relación puede no existir. Conviene revisar en la ficha de negocio qué significa su ausencia.

## Ver también

- [[08_garantia_incumplimiento]] — justificación de negocio del origen
- [[_Relaciones]] · [[Index]]
