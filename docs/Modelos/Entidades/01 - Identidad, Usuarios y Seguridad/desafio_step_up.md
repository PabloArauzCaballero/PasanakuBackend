---
tags:
  - entidad
  - modulo/01-identidad-usuarios-y-seguridad
tabla: desafio_step_up
modulo: "01 — Identidad, Usuarios y Seguridad"
clave_primaria: [id]
columnas: 13
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `desafio_step_up`

> Módulo [[01_identidad_usuarios|01 — Identidad, Usuarios y Seguridad]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `usuario_id` | UUID | FK IDX | no | FK, IDX |
| `proposito` | VARCHAR(20) | — | no | CK: RETIRO|PAGO_QR|TRANSFERENCIA|COMPRA|CUENTA_DESTINO|CAMBIO_CUENTA|ADMIN |
| `tipo_factor` | VARCHAR(20) | — | no | — |
| `emitido_en` | TIMESTAMPTZ | — | no | — |
| `expira_en` | TIMESTAMPTZ | IDX | no | IDX |
| `consumido_en` | TIMESTAMPTZ | — | sí | NULL |
| `audiencia` | VARCHAR(40) | — | sí | NULL |
| `acto` | VARCHAR(40) | — | sí | NULL |
| `recurso_id` | UUID | — | sí | NULL |
| `monto` | NUMERIC(14,2) | — | sí | NULL, CK: >= 0 |
| `moneda` | CHAR(3) | — | sí | NULL |
| `ligadura` | VARCHAR(64) | — | sí | NULL |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `usuario_id` | [[usuario]] | 01 | no | [[desafio_step_up.usuario_id → usuario]] |

## Entidades vecinas

[[usuario]]

## Ver también

- Justificación de negocio: [[01_identidad_usuarios]]
- Diagramas: `docs/entidades/01_identidad_usuarios.puml`
- Índice: [[_Entidades]] · [[Index]]
