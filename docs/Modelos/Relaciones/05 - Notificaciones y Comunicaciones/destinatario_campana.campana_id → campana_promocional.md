---
tags:
  - relacion
  - fk
  - modulo/05-notificaciones-y-comunicaciones
  - cross-modulo
origen: destinatario_campana
columna: campana_id
destino: campana_promocional
modulo_origen: "05"
modulo_destino: "11"
cross_modulo: true
opcional: false
cardinalidad: "no declarada en el diagrama"
---

# destinatario_campana.campana_id → campana_promocional

> **[[destinatario_campana]]** `.campana_id` → **[[campana_promocional]]**

| | |
| --- | --- |
| Entidad origen | [[destinatario_campana]] (módulo 05) |
| Entidad destino | [[campana_promocional]] (módulo 11) |
| Columna | `campana_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | sí ↗ |

> [!info] Referencia entre módulos
> Esta FK conecta el módulo 05 con el 11. En los diagramas se documenta en notas al pie y, cuando es polimórfica, se valida por aplicación o trigger en lugar de con una FK física.

## Ver también

- [[05_notificaciones]] — justificación de negocio del origen
- [[11_tarifas_comisiones]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
