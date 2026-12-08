---
tags:
  - relacion
  - fk
  - modulo/07-organizador-y-automatizacion
origen: solicitud_organizador
columna: kyc_reforzado_id
destino: diligencia_reforzada_comprobada
modulo_origen: "07"
modulo_destino: "07"
cross_modulo: false
opcional: true
cardinalidad: "uno a muchos (0..N)"
---

# solicitud_organizador.kyc_reforzado_id → diligencia_reforzada_comprobada

> **[[solicitud_organizador]]** `.kyc_reforzado_id` → **[[diligencia_reforzada_comprobada]]**

| | |
| --- | --- |
| Entidad origen | [[solicitud_organizador]] (módulo 07) |
| Entidad destino | [[diligencia_reforzada_comprobada]] (módulo 07) |
| Columna | `kyc_reforzado_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | no (admite NULL) |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "respalda" |

> [!note] Opcional
> La columna admite `NULL`: la relación puede no existir. Conviene revisar en la ficha de negocio qué significa su ausencia.

## Ver también

- [[07_organizador_automatizacion]] — justificación de negocio del origen
- [[07_organizador_automatizacion]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
