---
tags:
  - entidad
  - modulo/05-notificaciones-y-comunicaciones
tabla: cambio_proveedor
clase: CambioProveedor
modulo: "05 — Notificaciones y Comunicaciones"
clave_primaria: [id]
columnas: 13
fk_salientes: 1
fk_entrantes: 0
append_only: false
---

# `cambio_proveedor`

> Módulo [[05_notificaciones|05 — Notificaciones y Comunicaciones]] · clase `CambioProveedor`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `proveedor_id` | UUID | FK IDX | no | FK, IDX |
| `accion` | VARCHAR(10) | — | no | CK: ENCENDER|APAGAR|PRIORIDAD |
| `prioridad_anterior` | SMALLINT | — | sí | NULL |
| `prioridad_nueva` | SMALLINT | — | sí | NULL |
| `motivo` | VARCHAR(300) | — | no | — |
| `estado` | VARCHAR(10) | IDX | no | CK: PENDIENTE|APLICADO|RECHAZADO, IDX |
| `propuesto_por` | UUID | — | no | — |
| `propuesto_en` | TIMESTAMPTZ | — | no | — |
| `revisado_por` | UUID | — | sí | NULL |
| `revisado_en` | TIMESTAMPTZ | — | sí | NULL |
| `motivo_rechazo` | VARCHAR(300) | — | sí | NULL |
| `clave_idempotencia` | UUID | UQ | no | UQ |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_cambio_proveedor_cuatro_ojos` | CHECK | `propuesto_por`, `revisado_por` |
| `ck_cambio_proveedor_prioridad` | CHECK | `accion`, `prioridad_anterior`, `prioridad_nueva` |
| `ck_cambio_proveedor_rechazo_motivado` | CHECK | `estado`, `motivo_rechazo` |
| `ck_cambio_proveedor_resolucion` | CHECK | `estado`, `revisado_en`, `revisado_por` |
| `uq_cambio_proveedor_pendiente` | UNIQUE parcial | `proveedor_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `proveedor_id` | [[proveedor_mensajeria]] | 05 | no | [[cambio_proveedor.proveedor_id → proveedor_mensajeria]] |

## Entidades vecinas

[[proveedor_mensajeria]]

## Ver también

- Justificación de negocio: [[05_notificaciones]]
- Diagramas: `docs/entidades/05_notificaciones.puml`
- Índice: [[_Entidades]] · [[Index]]
