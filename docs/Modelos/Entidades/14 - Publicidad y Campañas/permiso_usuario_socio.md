---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: permiso_usuario_socio
clase: PermisoUsuarioSocio
modulo: "14 — Publicidad y Campañas"
clave_primaria: [id]
columnas: 7
fk_salientes: 3
fk_entrantes: 0
append_only: false
---

# `permiso_usuario_socio`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `PermisoUsuarioSocio`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `representante_socio_comercial_id` | UUID | FK IDX | no | FK, IDX |
| `permiso` | VARCHAR(30) | — | no | CK |
| `otorgado_por` | UUID | FK | no | FK |
| `otorgado_en` | TIMESTAMPTZ | — | no | — |
| `revocado_por` | UUID | FK | sí | FK, NULL |
| `revocado_en` | TIMESTAMPTZ | — | sí | NULL |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_permiso_usuario_socio_revocacion` | CHECK | `revocado_en`, `revocado_por` |
| `uq_permiso_usuario_socio_vigente` | UNIQUE parcial | `representante_socio_comercial_id`, `permiso` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `otorgado_por` | [[usuario]] | ↗ 01 | no | [[permiso_usuario_socio.otorgado_por → usuario]] |
| `representante_socio_comercial_id` | [[representante_socio_comercial]] | 14 | no | [[permiso_usuario_socio.representante_socio_comercial_id → representante_socio_comercial]] |
| `revocado_por` | [[usuario]] | ↗ 01 | sí | [[permiso_usuario_socio.revocado_por → usuario]] |

## Entidades vecinas

[[representante_socio_comercial]] · [[usuario]]

## Notas del modelo

> E7 (CU-145): permisos por accion de un usuario con rol
> A_MEDIDA. ADMIN, VENTAS y ATENCION son plantillas: sus
> permisos salen del rol y no se copian aca. Sin DELETE:
> quitar un permiso lo marca revocado (R-PUB-33).

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
