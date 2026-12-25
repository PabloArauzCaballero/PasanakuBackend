---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: socio_comercial
clase: SocioComercial
modulo: "14 — Publicidad y Campañas"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 14
fk_salientes: 2
fk_entrantes: 17
append_only: false
---

# `socio_comercial`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `SocioComercial` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `razon_social` | VARCHAR(150) | — | no | — |
| `numero_documento` | VARCHAR(30) | UQ | no | UQ |
| `rubro` | VARCHAR(60) | — | sí | NULL |
| `logo_url` | VARCHAR(500) | — | sí | NULL |
| `descripcion` | VARCHAR(600) | — | sí | NULL |
| `email_contacto` | VARCHAR(120) | — | no | — |
| `telefono_contacto` | VARCHAR(20) | — | sí | NULL |
| `matricula_seprec` | VARCHAR(30) | UQ | sí | UQ, NULL |
| `domicilio_legal` | VARCHAR(250) | — | sí | NULL |
| `representante_legal_id` | UUID | FK | sí | FK, NULL, M1 |
| `estado` | VARCHAR(15) | IDX | no | CK, IDX |
| `verificado_por` | UUID | FK | sí | FK, NULL |
| `creado_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ix_socio_comercial_busqueda` | INDEX | expresión |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `representante_legal_id` | [[usuario]] | ↗ 01 | sí | [[socio_comercial.representante_legal_id → usuario]] |
| `verificado_por` | [[usuario]] | ↗ 01 | sí | [[socio_comercial.verificado_por → usuario]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[actuacion_expediente_kyb]] | `socio_comercial_id` | 14 | [[actuacion_expediente_kyb.socio_comercial_id → socio_comercial]] |
| [[anunciante]] | `socio_comercial_id` | 14 | [[anunciante.socio_comercial_id → socio_comercial]] |
| [[beneficiario_final_socio]] | `socio_comercial_id` | 14 | [[beneficiario_final_socio.socio_comercial_id → socio_comercial]] |
| [[coincidencia_por_aclarar]] | `socio_comercial_id` | 14 | [[coincidencia_por_aclarar.socio_comercial_id → socio_comercial]] |
| [[compra_a_aliado]] | `socio_comercial_id` | 14 | [[compra_a_aliado.socio_comercial_id → socio_comercial]] |
| [[cribado_de_socio]] | `socio_comercial_id` | 14 | [[cribado_de_socio.socio_comercial_id → socio_comercial]] |
| [[documento_socio_comercial]] | `socio_comercial_id` | 14 | [[documento_socio_comercial.socio_comercial_id → socio_comercial]] |
| [[expediente_kyb_socio]] | `socio_comercial_id` | 14 | [[expediente_kyb_socio.socio_comercial_id → socio_comercial]] |
| [[importacion_catalogo]] | `socio_comercial_id` | 14 | [[importacion_catalogo.socio_comercial_id → socio_comercial]] |
| [[paquete_asignado_socio]] | `socio_comercial_id` | 14 | [[paquete_asignado_socio.socio_comercial_id → socio_comercial]] |
| [[posible_vinculo_negocio]] | `socio_comercial_id` | 14 | [[posible_vinculo_negocio.socio_comercial_id → socio_comercial]] |
| [[publicacion_comercial]] | `socio_comercial_id` | 14 | [[publicacion_comercial.socio_comercial_id → socio_comercial]] |
| [[representante_legal_anterior]] | `socio_comercial_id` | 14 | [[representante_legal_anterior.socio_comercial_id → socio_comercial]] |
| [[representante_socio_comercial]] | `socio_comercial_id` | 14 | [[representante_socio_comercial.socio_comercial_id → socio_comercial]] |
| [[resena_compra]] | `socio_comercial_id` | 14 | [[resena_compra.socio_comercial_id → socio_comercial]] |
| [[sucursal_socio]] | `socio_comercial_id` | 14 | [[sucursal_socio.socio_comercial_id → socio_comercial]] |
| [[sugerencia_socio]] | `socio_comercial_id` | 14 | [[sugerencia_socio.socio_comercial_id → socio_comercial]] |

## Entidades vecinas

[[actuacion_expediente_kyb]] · [[anunciante]] · [[beneficiario_final_socio]] · [[coincidencia_por_aclarar]] · [[compra_a_aliado]] · [[cribado_de_socio]] · [[documento_socio_comercial]] · [[expediente_kyb_socio]] · [[importacion_catalogo]] · [[paquete_asignado_socio]] · [[posible_vinculo_negocio]] · [[publicacion_comercial]] · [[representante_legal_anterior]] · [[representante_socio_comercial]] · [[resena_compra]] · [[sucursal_socio]] · [[sugerencia_socio]] · [[usuario]]

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
