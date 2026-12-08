---
tags:
  - entidad
  - modulo/07-organizador-y-automatizacion
tabla: diligencia_reforzada_comprobada
modulo: "07 — Organizador y Automatización"
clave_primaria: [id]
columnas: 4
fk_salientes: 0
fk_entrantes: 1
append_only: false
---

# `diligencia_reforzada_comprobada`

> Módulo [[07_organizador_automatizacion|07 — Organizador y Automatización]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `usuario_id` | UUID | IDX | no | IDX |
| `nivel` | VARCHAR(15) | — | sí | NULL |
| `comprobada_en` | TIMESTAMPTZ | — | no | — |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[solicitud_organizador]] | `kyc_reforzado_id` | 07 | [[solicitud_organizador.kyc_reforzado_id → diligencia_reforzada_comprobada]] |

## Entidades vecinas

[[solicitud_organizador]]

## Ver también

- Justificación de negocio: [[07_organizador_automatizacion]]
- Diagramas: `docs/entidades/07_organizador_automatizacion.puml`
- Índice: [[_Entidades]] · [[Index]]
