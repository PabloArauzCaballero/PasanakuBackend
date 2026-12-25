---
tags:
  - entidad
  - modulo/09-auditoria-reportes-y-cumplimiento
tabla: sesion_error_cliente
clase: SesionErrorCliente
modulo: "09 — Auditoría, Reportes y Cumplimiento"
clave_primaria: [id]
columnas: 8
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `sesion_error_cliente`

> Módulo [[09_auditoria_reportes|09 — Auditoría, Reportes y Cumplimiento]] · clase `SesionErrorCliente`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `grupo_error_cliente_id` | UUID | FK | no | FK |
| `sesion_id` | UUID | UQ | no | UQ+grupo_error_cliente_id+version_app |
| `version_app` | VARCHAR(40) | — | no | — |
| `plataforma` | VARCHAR(40) | — | no | — |
| `correlacion` | VARCHAR(36) | — | sí | NULL |
| `veces` | BIGINT | — | no | CK: >= 0 |
| `ultima_vez_en` | TIMESTAMPTZ | IDX | no | IDX |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `grupo_error_cliente_id` | [[grupo_error_cliente]] | 09 | no | [[sesion_error_cliente.grupo_error_cliente_id → grupo_error_cliente]] |

## Entidades vecinas

[[grupo_error_cliente]]

## Ver también

- Justificación de negocio: [[09_auditoria_reportes]]
- Diagramas: `docs/entidades/09_auditoria_reportes.puml`
- Índice: [[_Entidades]] · [[Index]]
