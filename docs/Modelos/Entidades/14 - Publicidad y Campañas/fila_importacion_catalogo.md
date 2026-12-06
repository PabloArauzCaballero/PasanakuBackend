---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: fila_importacion_catalogo
clase: FilaImportacionCatalogo
modulo: "14 — Publicidad y Campañas"
clave_primaria: [id]
columnas: 7
fk_salientes: 2
fk_entrantes: 0
append_only: false
---

# `fila_importacion_catalogo`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `FilaImportacionCatalogo`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `importacion_catalogo_id` | UUID | FK IDX | no | FK, IDX |
| `numero_fila` | INTEGER | UQ | no | UQ+importacion_catalogo_id |
| `datos` | JSONB | — | no | — |
| `errores` | JSONB | — | sí | NULL |
| `estado` | VARCHAR(10) | — | no | CK |
| `publicacion_comercial_id` | UUID | FK | sí | FK, NULL |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `importacion_catalogo_id` | [[importacion_catalogo]] | 14 | no | [[fila_importacion_catalogo.importacion_catalogo_id → importacion_catalogo]] |
| `publicacion_comercial_id` | [[publicacion_comercial]] | 14 | sí | [[fila_importacion_catalogo.publicacion_comercial_id → publicacion_comercial]] |

## Entidades vecinas

[[importacion_catalogo]] · [[publicacion_comercial]]

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
