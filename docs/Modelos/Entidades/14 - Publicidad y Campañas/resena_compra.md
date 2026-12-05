---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: resena_compra
clase: ResenaCompra
modulo: "14 — Publicidad y Campañas"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 17
fk_salientes: 5
fk_entrantes: 1
append_only: false
---

# `resena_compra`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `ResenaCompra` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `compra_a_aliado_id` | UUID | FK UQ | no | FK, UQ |
| `publicacion_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `socio_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `escrita_por` | UUID | FK IDX | no | FK, IDX |
| `estrellas_producto` | SMALLINT | — | no | CK: 1-5 |
| `estrellas_socio` | SMALLINT | — | no | CK: 1-5 |
| `texto` | VARCHAR(1000) | — | sí | NULL |
| `texto_filtrado` | BOOLEAN | — | no | — |
| `estado_moderacion` | VARCHAR(15) | IDX | no | CK, IDX |
| `respuesta_socio` | VARCHAR(1000) | — | sí | NULL |
| `respondida_por` | UUID | FK | sí | FK, NULL |
| `respondida_en` | TIMESTAMPTZ | — | sí | NULL |
| `clave_respuesta` | VARCHAR(100) | UQ | sí | NULL |
| `clave_idempotencia` | VARCHAR(100) | UQ | no | UQ |
| `creada_en` | TIMESTAMPTZ | — | no | — |
| `actualizada_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_resena_compra_respuesta` | CHECK | `clave_respuesta`, `respondida_en`, `respondida_por`, `respuesta_socio` |
| `uq_resena_compra_clave_respuesta` | UNIQUE | `clave_respuesta` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `compra_a_aliado_id` | [[compra_a_aliado]] | 14 | no | [[resena_compra.compra_a_aliado_id → compra_a_aliado]] |
| `escrita_por` | [[usuario]] | ↗ 01 | no | [[resena_compra.escrita_por → usuario]] |
| `publicacion_comercial_id` | [[publicacion_comercial]] | 14 | no | [[resena_compra.publicacion_comercial_id → publicacion_comercial]] |
| `respondida_por` | [[usuario]] | ↗ 01 | sí | [[resena_compra.respondida_por → usuario]] |
| `socio_comercial_id` | [[socio_comercial]] | 14 | no | [[resena_compra.socio_comercial_id → socio_comercial]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[denuncia_resena]] | `resena_compra_id` | 14 | [[denuncia_resena.resena_compra_id → resena_compra]] |

## Entidades vecinas

[[compra_a_aliado]] · [[denuncia_resena]] · [[publicacion_comercial]] · [[socio_comercial]] · [[usuario]]

## Notas del modelo

> MKT Ola 1 (H1.S4, D8): una resena por compra
> (UNIQUE compra_a_aliado_id). Solo quien compro y
> solo con la entrega confirmada: el trigger de
> R-PUB-10 lo exige en la escritura. Se publica al
> instante con el filtro automatico; la denuncia la
> manda a EN_REVISION. Producto y socio copian los de
> la compra (no los elige quien escribe).

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
