---
tags:
  - entidad
  - modulo/04-entregas-de-fondo
tabla: verificacion_cuenta_destino
modulo: "04 — Entregas de Fondo"
clave_primaria: [id]
columnas: 13
fk_salientes: 3
fk_entrantes: 1
append_only: false
---

# `verificacion_cuenta_destino`

> Módulo [[04_entregas_fondo|04 — Entregas de Fondo]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `cuenta_destino_id` | UUID | FK IDX | no | FK, IDX |
| `verificada_por` | UUID | FK IDX | no | FK, IDX |
| `revisa_a_id` | UUID | FK UQ | sí | FK, UQ, NULL, P-25b la decision RECHAZADA que esta revision vuelve a decidir |
| `decision` | VARCHAR(10) | — | no | CK: VERIFICADA|RECHAZADA |
| `motivo` | VARCHAR(300) | — | no | — |
| `jti` | UUID | UQ | no | UQ, la evidencia step-up de la verificacion se usa una sola vez |
| `clave_idempotencia` | VARCHAR(80) | UQ | no | UQ, una decision por clave |
| `decidida_en` | TIMESTAMPTZ | — | no | — |
| `bloqueada_hasta` | TIMESTAMPTZ | — | sí | NULL |
| `entidad_decidida` | VARCHAR(60) | — | sí | NULL, el banco sobre el que se decidio |
| `tipo_decidido` | VARCHAR(15) | — | sí | NULL, el tipo de cuenta sobre el que se decidio |
| `moneda_decidida` | CHAR(3) | — | sí | NULL, la moneda sobre la que se decidio |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `uq_verificacion_cuenta_destino_inicial` | UNIQUE parcial | `cuenta_destino_id` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `cuenta_destino_id` | [[cuenta_bancaria_beneficiario]] | 04 | no | [[verificacion_cuenta_destino.cuenta_destino_id → cuenta_bancaria_beneficiario]] |
| `revisa_a_id` | [[verificacion_cuenta_destino]] | 04 | sí | [[verificacion_cuenta_destino.revisa_a_id → verificacion_cuenta_destino]] |
| `verificada_por` | [[usuario]] | ↗ 01 | no | [[verificacion_cuenta_destino.verificada_por → usuario]] |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[verificacion_cuenta_destino]] | `revisa_a_id` | 04 | [[verificacion_cuenta_destino.revisa_a_id → verificacion_cuenta_destino]] |

## Entidades vecinas

[[cuenta_bancaria_beneficiario]] · [[usuario]] · [[verificacion_cuenta_destino]]

## Ver también

- Justificación de negocio: [[04_entregas_fondo]]
- Diagramas: `docs/entidades/04_entregas_fondo.puml`
- Índice: [[_Entidades]] · [[Index]]
