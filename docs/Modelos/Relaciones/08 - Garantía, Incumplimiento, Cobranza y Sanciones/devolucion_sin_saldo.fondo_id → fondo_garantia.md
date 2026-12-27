---
tags:
  - relacion
  - fk
  - modulo/08-garantia-incumplimiento-cobranza-y-sanciones
origen: devolucion_sin_saldo
columna: fondo_id
destino: fondo_garantia
modulo_origen: "08"
modulo_destino: "08"
cross_modulo: false
opcional: false
cardinalidad: "no declarada en el diagrama"
---

# devolucion_sin_saldo.fondo_id → fondo_garantia

> **[[devolucion_sin_saldo]]** `.fondo_id` → **[[fondo_garantia]]**

| | |
| --- | --- |
| Entidad origen | [[devolucion_sin_saldo]] (módulo 08) |
| Entidad destino | [[fondo_garantia]] (módulo 08) |
| Columna | `fondo_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |

## Ver también

- [[08_garantia_incumplimiento]] — justificación de negocio del origen
- [[08_garantia_incumplimiento]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
