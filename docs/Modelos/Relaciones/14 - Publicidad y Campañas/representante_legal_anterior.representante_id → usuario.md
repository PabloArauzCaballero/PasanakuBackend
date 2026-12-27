---
tags:
  - relacion
  - fk
  - modulo/14-publicidad-y-campanas
  - cross-modulo
origen: representante_legal_anterior
columna: representante_id
destino: usuario
modulo_origen: "14"
modulo_destino: "01"
cross_modulo: true
opcional: false
cardinalidad: "no declarada en el diagrama"
---

# representante_legal_anterior.representante_id → usuario

> **[[representante_legal_anterior]]** `.representante_id` → **[[usuario]]**

| | |
| --- | --- |
| Entidad origen | [[representante_legal_anterior]] (módulo 14) |
| Entidad destino | [[usuario]] (módulo 01) |
| Columna | `representante_id` — UUID |
| Cardinalidad | no declarada en el diagrama |
| Obligatoria | sí |
| Uno a uno | no |
| Cruza módulos | sí ↗ |

> [!info] Referencia entre módulos
> Esta FK conecta el módulo 14 con el 01. En los diagramas se documenta en notas al pie y, cuando es polimórfica, se valida por aplicación o trigger en lugar de con una FK física.

## Ver también

- [[14_publicidad_campanas]] — justificación de negocio del origen
- [[01_identidad_usuarios]] — justificación de negocio del destino
- [[_Relaciones]] · [[Index]]
