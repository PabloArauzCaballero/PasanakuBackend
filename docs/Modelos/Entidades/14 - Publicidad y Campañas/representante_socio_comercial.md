---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: representante_socio_comercial
clase: RepresentanteSocioComercial
modulo: "14 — Publicidad y Campañas"
clave_primaria: [id]
columnas: 9
fk_salientes: 3
fk_entrantes: 0
append_only: false
---

# `representante_socio_comercial`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `RepresentanteSocioComercial`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `socio_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `usuario_id` | UUID | FK IDX | no | FK, IDX |
| `estado` | VARCHAR(10) | — | no | CK |
| `rol` | VARCHAR(10) | — | sí | CK, NULL |
| `registrado_por` | UUID | FK | no | FK |
| `creado_en` | TIMESTAMPTZ | — | no | — |
| `version` | BIGINT | — | sí | NULL |
| `version_difundida` | BIGINT | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ix_representante_socio_sin_difundir` | INDEX parcial | `id` |
| `uq_representante_socio_usuario` | UNIQUE | `socio_comercial_id`, `usuario_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `registrado_por` | [[usuario]] | ↗ 01 | no | [[representante_socio_comercial.registrado_por → usuario]] |
| `socio_comercial_id` | [[socio_comercial]] | 14 | no | [[representante_socio_comercial.socio_comercial_id → socio_comercial]] |
| `usuario_id` | [[usuario]] | ↗ 01 | no | [[representante_socio_comercial.usuario_id → usuario]] |

## Entidades vecinas

[[socio_comercial]] · [[usuario]]

## Notas del modelo

> CORR-C H5: que usuario actua por el socio comercial
> (confirma la entrega de una compra). Sin esta fila nadie
> confirma: el control a nivel de objeto (BOLA) compara el
> socio de la compra con el del representante ACTIVO.
> UNIQUE (socio_comercial_id, usuario_id) (R-PUB-08).
> MKT Ola 2 (CU-145, D14): rol del usuario en el
> portal del socio (ADMIN | VENTAS | ATENCION). NULL
> = representante anterior a la Ola 2, sin portal.

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
