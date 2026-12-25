---
tags:
  - relacion
  - fk
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
origen: alerta_cumplimiento
columna: reporte_sospechoso_id
destino: reporte_operacion_sospechosa
modulo_origen: "12"
modulo_destino: "12"
cross_modulo: false
opcional: true
cardinalidad: "uno a muchos (0..N)"
---

# alerta_cumplimiento.reporte_sospechoso_id → reporte_operacion_sospechosa

> **[[alerta_cumplimiento]]** `.reporte_sospechoso_id` → **[[reporte_operacion_sospechosa]]**

| | |
| --- | --- |
| Entidad origen | [[alerta_cumplimiento]] (módulo 12) |
| Entidad destino | [[reporte_operacion_sospechosa]] (módulo 12) |
| Columna | `reporte_sospechoso_id` — UUID |
| Cardinalidad | uno a muchos (0..N) |
| Obligatoria | no (admite NULL) |
| Uno a uno | no |
| Cruza módulos | no |
| Semántica | "consolida" |

> [!note] Opcional
> La columna admite `NULL`: la relación puede no existir. Conviene revisar en la ficha de negocio qué significa su ausencia.

## Ver también

- [[12_cumplimiento_asfi]] — justificación de negocio del origen
- [[12_cumplimiento_asfi]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
