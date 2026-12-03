---
tags:
  - relacion
  - fk
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
origen: caso_investigacion_lft
columna: reporte_operacion_sospechosa_id
destino: reporte_operacion_sospechosa
modulo_origen: "12"
modulo_destino: "12"
cross_modulo: false
opcional: true
cardinalidad: "no declarada en el diagrama"
---

# caso_investigacion_lft.reporte_operacion_sospechosa_id → reporte_operacion_sospechosa

> **[[caso_investigacion_lft]]** `.reporte_operacion_sospechosa_id` → **[[reporte_operacion_sospechosa]]**

| | |
| --- | --- |
| Entidad origen | [[caso_investigacion_lft]] (módulo 12) |
| Entidad destino | [[reporte_operacion_sospechosa]] (módulo 12) |
| Columna | `reporte_operacion_sospechosa_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | no (admite NULL) |
| Uno a uno | no |
| Cruza módulos | no |

> [!note] Opcional
> La columna admite `NULL`: la relación puede no existir. Conviene revisar en la ficha de negocio qué significa su ausencia.

## Ver también

- [[12_cumplimiento_asfi]] — justificación de negocio del origen
- [[12_cumplimiento_asfi]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
