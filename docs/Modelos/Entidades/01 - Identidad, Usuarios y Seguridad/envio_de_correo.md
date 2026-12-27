---
tags:
  - entidad
  - modulo/01-identidad-usuarios-y-seguridad
tabla: envio_de_correo
modulo: "01 — Identidad, Usuarios y Seguridad"
clave_primaria: [id]
columnas: 7
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `envio_de_correo`

> Módulo [[01_identidad_usuarios|01 — Identidad, Usuarios y Seguridad]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `parte` | VARCHAR(20) | — | no | CK: ALTA|RECUPERACION|INGRESO|DINERO|SOCIO|INTERNO |
| `usuario_id` | UUID | FK IDX | sí | FK, NULL, IDX |
| `huella_de_red` | VARCHAR(64) | IDX | sí | NULL, IDX |
| `negocio_id` | UUID | IDX | sí | NULL, IDX |
| `reservado_en` | TIMESTAMPTZ | IDX | no | IDX |
| `devuelto_en` | TIMESTAMPTZ | — | sí | NULL |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `usuario_id` | [[usuario]] | 01 | sí | [[envio_de_correo.usuario_id → usuario]] |

## Entidades vecinas

[[usuario]]

## Ver también

- Justificación de negocio: [[01_identidad_usuarios]]
- Diagramas: `docs/entidades/01_identidad_usuarios.puml`
- Índice: [[_Entidades]] · [[Index]]
