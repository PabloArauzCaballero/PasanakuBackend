---
tags:
  - relacion
  - fk
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
origen: titular_afectado
columna: lista_afectados_incidente_id
destino: lista_afectados_incidente
modulo_origen: "12"
modulo_destino: "12"
cross_modulo: false
opcional: false
cardinalidad: "uno a muchos (1..N)"
---

# titular_afectado.lista_afectados_incidente_id → lista_afectados_incidente

> **[[titular_afectado]]** `.lista_afectados_incidente_id` → **[[lista_afectados_incidente]]**

| | |
| --- | --- |
| Entidad origen | [[titular_afectado]] (módulo 12) |
| Entidad destino | [[lista_afectados_incidente]] (módulo 12) |
| Columna | `lista_afectados_incidente_id` — UUID |
| Cardinalidad | uno a muchos (1..N) |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "nombra a" |

## Ver también

- [[12_cumplimiento_asfi]] — justificación de negocio del origen
- [[12_cumplimiento_asfi]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
