---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: documento_socio_comercial
clase: DocumentoSocioComercial
modulo: "14 — Publicidad y Campañas"
clave_primaria: [id]
columnas: 11
fk_salientes: 2
fk_entrantes: 0
append_only: false
---

# `documento_socio_comercial`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `DocumentoSocioComercial`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `socio_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `tipo` | VARCHAR(25) | — | no | CK |
| `clave_objeto` | VARCHAR(300) | UQ | no | UQ |
| `tipo_contenido` | VARCHAR(60) | — | no | — |
| `tamano_bytes` | INTEGER | — | no | CK: > 0 |
| `huella_sha256` | CHAR(64) | — | no | — |
| `estado` | VARCHAR(12) | — | no | CK |
| `subido_por` | UUID | FK | no | FK |
| `clave_idempotencia` | VARCHAR(100) | UQ | no | UQ |
| `creado_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `uq_documento_socio_comercial_vigente` | UNIQUE parcial | `socio_comercial_id`, `tipo` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `socio_comercial_id` | [[socio_comercial]] | 14 | no | [[documento_socio_comercial.socio_comercial_id → socio_comercial]] |
| `subido_por` | [[usuario]] | ↗ 01 | no | [[documento_socio_comercial.subido_por → usuario]] |

## Entidades vecinas

[[socio_comercial]] · [[usuario]]

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
