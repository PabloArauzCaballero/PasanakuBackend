---
tags:
  - entidad
  - modulo/05-notificaciones-y-comunicaciones
tabla: destinatario_campana
clase: DestinatarioCampana
modulo: "05 — Notificaciones y Comunicaciones"
clave_primaria: [id]
columnas: 11
fk_salientes: 2
fk_entrantes: 0
append_only: false
---

# `destinatario_campana`

> Módulo [[05_notificaciones|05 — Notificaciones y Comunicaciones]] · clase `DestinatarioCampana`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `campana_id` | UUID | FK IDX | no | FK, IDX |
| `usuario_id` | UUID | FK UQ IDX | no | FK, IDX, UQ+campana_id, M1 |
| `estado` | VARCHAR(12) | IDX | no | CK, IDX |
| `motivo` | VARCHAR(40) | — | sí | NULL |
| `intentos` | SMALLINT | — | no | — |
| `reservado_hasta` | TIMESTAMPTZ | — | sí | NULL |
| `contado_en` | TIMESTAMPTZ | — | sí | NULL |
| `aceptado_en` | TIMESTAMPTZ | — | sí | NULL |
| `tocado_en` | TIMESTAMPTZ | — | sí | NULL |
| `convertido_en` | TIMESTAMPTZ | — | sí | NULL |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `campana_id` | [[campana_promocional]] | ↗ 11 | no | [[destinatario_campana.campana_id → campana_promocional]] |
| `usuario_id` | [[usuario]] | ↗ 01 | no | [[destinatario_campana.usuario_id → usuario]] |

## Entidades vecinas

[[campana_promocional]] · [[usuario]]

## Ver también

- Justificación de negocio: [[05_notificaciones]]
- Diagramas: `docs/entidades/05_notificaciones.puml`
- Índice: [[_Entidades]] · [[Index]]
