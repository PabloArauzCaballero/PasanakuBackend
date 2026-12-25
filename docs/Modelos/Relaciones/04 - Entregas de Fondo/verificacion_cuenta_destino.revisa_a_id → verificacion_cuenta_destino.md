---
tags:
  - relacion
  - fk
  - modulo/04-entregas-de-fondo
origen: verificacion_cuenta_destino
columna: revisa_a_id
destino: verificacion_cuenta_destino
modulo_origen: "04"
modulo_destino: "04"
cross_modulo: false
opcional: true
cardinalidad: "uno a uno, ambos opcionales"
---

# verificacion_cuenta_destino.revisa_a_id → verificacion_cuenta_destino

> **[[verificacion_cuenta_destino]]** `.revisa_a_id` → **[[verificacion_cuenta_destino]]**

| | |
| --- | --- |
| Entidad origen | [[verificacion_cuenta_destino]] (módulo 04) |
| Entidad destino | [[verificacion_cuenta_destino]] (módulo 04) |
| Columna | `revisa_a_id` — UUID |
| Cardinalidad | uno a uno, ambos opcionales |
| Obligatoria | no (admite NULL) |
| Uno a uno | sí (columna UNIQUE) |
| Cruza módulos | no |
| Semántica | "revisa (P-25b)" |

> [!note] Opcional
> La columna admite `NULL`: la relación puede no existir. Conviene revisar en la ficha de negocio qué significa su ausencia.

## Ver también

- [[04_entregas_fondo]] — justificación de negocio del origen
- [[04_entregas_fondo]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
