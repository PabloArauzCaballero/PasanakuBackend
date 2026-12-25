---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: paquete_socio
clase: PaqueteSocio
modulo: "14 — Publicidad y Campañas"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 17
fk_salientes: 2
fk_entrantes: 2
append_only: false
---

# `paquete_socio`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `PaqueteSocio` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `codigo` | VARCHAR(40) | UQ | no | UQ |
| `nombre` | VARCHAR(60) | — | no | — |
| `descripcion` | VARCHAR(300) | — | no | — |
| `max_productos` | INTEGER | — | sí | NULL |
| `max_sucursales` | INTEGER | — | sí | NULL |
| `max_usuarios` | INTEGER | — | sí | NULL |
| `incluye_chat` | BOOLEAN | — | no | — |
| `incluye_publicidad` | BOOLEAN | — | no | — |
| `incluye_importacion` | BOOLEAN | — | no | — |
| `todas_las_categorias` | BOOLEAN | — | no | — |
| `estado` | VARCHAR(10) | — | no | CK |
| `version` | INTEGER | — | no | — |
| `creado_por` | UUID | FK | sí | FK, NULL |
| `creado_en` | TIMESTAMPTZ | — | no | — |
| `actualizado_por` | UUID | FK | sí | FK, NULL |
| `actualizado_en` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_paquete_socio_topes` | CHECK | `max_productos`, `max_sucursales`, `max_usuarios` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `actualizado_por` | [[usuario]] | ↗ 01 | sí | [[paquete_socio.actualizado_por → usuario]] |
| `creado_por` | [[usuario]] | ↗ 01 | sí | [[paquete_socio.creado_por → usuario]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[paquete_asignado_socio]] | `paquete_socio_id` | 14 | [[paquete_asignado_socio.paquete_socio_id → paquete_socio]] |
| [[paquete_socio_categoria]] | `paquete_socio_id` | 14 | [[paquete_socio_categoria.paquete_socio_id → paquete_socio]] |

## Entidades vecinas

[[paquete_asignado_socio]] · [[paquete_socio_categoria]] · [[usuario]]

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
