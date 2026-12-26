---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
  - append-only
tabla: linea_factura_publicidad
modulo: "14 — Publicidad y Campañas"
clave_primaria: [id]
columnas: 7
fk_salientes: 2
fk_entrantes: 0
append_only: true
---

# `linea_factura_publicidad`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · **append-only** (sin `UPDATE`/`DELETE`)

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `factura_publicidad_id` | UUID | FK UQ | no | FK, UQ+campana_publicitaria_id+periodo_consumo |
| `campana_publicitaria_id` | UUID | FK IDX | no | FK, IDX |
| `periodo_consumo` | VARCHAR(7) | — | sí | NULL |
| `consumo` | DECIMAL(14,4) | — | no | CK: >= 0 |
| `monto` | DECIMAL(14,2) | — | no | CK: >= 0 |
| `moneda` | CHAR(3) | — | no | — |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `campana_publicitaria_id` | [[campana_publicitaria]] | 14 | no | [[linea_factura_publicidad.campana_publicitaria_id → campana_publicitaria]] |
| `factura_publicidad_id` | [[factura_publicidad]] | 14 | no | [[linea_factura_publicidad.factura_publicidad_id → factura_publicidad]] |

## Entidades vecinas

[[campana_publicitaria]] · [[factura_publicidad]]

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
