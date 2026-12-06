---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: importacion_catalogo
clase: ImportacionCatalogo
modulo: "14 — Publicidad y Campañas"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 15
fk_salientes: 3
fk_entrantes: 1
append_only: false
---

# `importacion_catalogo`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `ImportacionCatalogo` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `socio_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `formato` | VARCHAR(5) | — | no | CK |
| `estado` | VARCHAR(12) | IDX | no | CK, IDX |
| `clave_objeto_planilla` | VARCHAR(300) | — | no | — |
| `clave_objeto_imagenes` | VARCHAR(300) | — | sí | NULL |
| `filas_total` | INTEGER | — | no | CK: >= 0 |
| `filas_validas` | INTEGER | — | no | CK: >= 0 |
| `filas_con_error` | INTEGER | — | no | CK: >= 0 |
| `cargada_por` | UUID | FK | no | FK |
| `confirmada_por` | UUID | FK | sí | FK, NULL |
| `confirmada_en` | TIMESTAMPTZ | — | sí | NULL |
| `clave_idempotencia` | VARCHAR(100) | UQ | no | UQ |
| `creada_en` | TIMESTAMPTZ | — | no | — |
| `actualizada_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_importacion_catalogo_confirmada` | CHECK | `confirmada_en`, `confirmada_por`, `estado`, `filas_con_error` |
| `ck_importacion_catalogo_filas` | CHECK | `filas_con_error`, `filas_total`, `filas_validas` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `cargada_por` | [[usuario]] | ↗ 01 | no | [[importacion_catalogo.cargada_por → usuario]] |
| `confirmada_por` | [[usuario]] | ↗ 01 | sí | [[importacion_catalogo.confirmada_por → usuario]] |
| `socio_comercial_id` | [[socio_comercial]] | 14 | no | [[importacion_catalogo.socio_comercial_id → socio_comercial]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[fila_importacion_catalogo]] | `importacion_catalogo_id` | 14 | [[fila_importacion_catalogo.importacion_catalogo_id → importacion_catalogo]] |

## Entidades vecinas

[[fila_importacion_catalogo]] · [[socio_comercial]] · [[usuario]]

## Notas del modelo

> MKT Ola 2 (CU-144, D12): planilla CSV/XLSX con
> vista previa. Cada fila guarda sus errores por
> celda; nada se crea hasta confirmar. CONFIRMADA y
> DESCARTADA son terminales (R-PUB-14).

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
