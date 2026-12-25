---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: anunciante
clase: Anunciante
modulo: "14 — Publicidad y Campañas"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 8
fk_salientes: 1
fk_entrantes: 2
append_only: false
---

# `anunciante`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `Anunciante` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `tipo` | VARCHAR(15) | IDX | no | CK, IDX |
| `usuario_creador_id` | UUID | IDX | sí | NULL, IDX, M1 |
| `socio_comercial_id` | UUID | FK IDX | sí | FK, NULL, IDX |
| `usuario_dueno_id` | UUID | IDX | sí | NULL, IDX, M1 |
| `razon_social_facturacion` | VARCHAR(150) | — | no | — |
| `estado` | VARCHAR(15) | IDX | no | CK, IDX |
| `creado_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_anunciante_tipo_exclusivo` | CHECK | `socio_comercial_id`, `tipo`, `usuario_creador_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `socio_comercial_id` | [[socio_comercial]] | 14 | sí | [[anunciante.socio_comercial_id → socio_comercial]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[cuenta_publicitaria]] | `anunciante_id` | 14 | [[cuenta_publicitaria.anunciante_id → anunciante]] |
| [[pieza_creativa]] | `anunciante_id` | 14 | [[pieza_creativa.anunciante_id → anunciante]] |

## Entidades vecinas

[[cuenta_publicitaria]] · [[pieza_creativa]] · [[socio_comercial]]

## Notas del modelo

> CHECK ck_anunciante_tipo_exclusivo:
> (tipo = 'ORGANIZADOR' AND usuario_creador_id IS NOT NULL
> AND socio_comercial_id IS NULL) OR
> (tipo = 'SOCIO_COMERCIAL' AND socio_comercial_id IS NOT NULL
> AND usuario_creador_id IS NULL).
> usuario_creador_id -> usuario.id (M1): quien paga,
> jamas quien cobra (RN-18). REFERENCIA LOGICA, sin
> clave foranea (regla 98.1.1): identidad es otro servicio; que sea
> creador de un grupo con KYC aprobado se pregunta por contrato (S2).
> usuario_dueno_id -> usuario.id (M1), D8-B (Pablo, 2026-12-10): el
> usuario con rol ANUNCIANTE que opera SOLO las campanas y
> piezas de este anunciante. REFERENCIA LOGICA, sin clave
> foranea (identidad es otro servicio). NULL = sin duenio
> asignado: nadie lo opera salvo backoffice (cierra el 403).
> Expandir antes de contraer: la columna es opcional. NO se
> llama usuario_id a proposito: fn_seg_aplicar_rls() pone
> «denegar por omision» a toda tabla con esa columna y
> ocultaria los anunciantes a backoffice y a publicidad.

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
