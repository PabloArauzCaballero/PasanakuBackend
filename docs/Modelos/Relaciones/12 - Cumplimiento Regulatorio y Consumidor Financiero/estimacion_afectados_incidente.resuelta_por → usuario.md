---
tags:
  - relacion
  - fk
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
  - cross-modulo
origen: estimacion_afectados_incidente
columna: resuelta_por
destino: usuario
modulo_origen: "12"
modulo_destino: "01"
cross_modulo: true
opcional: true
cardinalidad: "no declarada en el diagrama"
---

# estimacion_afectados_incidente.resuelta_por → usuario

> **[[estimacion_afectados_incidente]]** `.resuelta_por` → **[[usuario]]**

| | |
| --- | --- |
| Entidad origen | [[estimacion_afectados_incidente]] (módulo 12) |
| Entidad destino | [[usuario]] (módulo 01) |
| Columna | `resuelta_por` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | no (admite NULL) |
| Uno a uno | no |
| Cruza módulos | sí ↗ |

> [!info] Referencia entre módulos
> Esta FK conecta el módulo 12 con el 01. En los diagramas se documenta en notas al pie y, cuando es polimórfica, se valida por aplicación o trigger en lugar de con una FK física.

> [!note] Opcional
> La columna admite `NULL`: la relación puede no existir. Conviene revisar en la ficha de negocio qué significa su ausencia.

## Ver también

- [[12_cumplimiento_asfi]] — justificación de negocio del origen
- [[01_identidad_usuarios]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
