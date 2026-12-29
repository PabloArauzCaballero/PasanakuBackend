---
tags:
  - entidad
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
tabla: cribado_contraparte
clase: CribadoContraparte
modulo: "12 — Cumplimiento Regulatorio y Consumidor Financiero"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 18
fk_salientes: 3
fk_entrantes: 1
append_only: false
---

# `cribado_contraparte`

> Módulo [[12_cumplimiento_asfi|12 — Cumplimiento Regulatorio y Consumidor Financiero]] · clase `CribadoContraparte` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `tipo_contraparte` | VARCHAR(20) | — | no | CK |
| `referencia_id` | UUID | IDX | no | IDX, polimorfica |
| `usuario_id` | UUID | FK IDX | sí | FK, NULL, IDX |
| `resultado` | VARCHAR(25) | IDX | no | CK, IDX |
| `coincidencias` | SMALLINT | — | no | CK: >= 0 |
| `fuerza` | VARCHAR(10) | — | sí | CK, NULL |
| `documento_comparado` | BOOLEAN | — | sí | NULL |
| `huella_coincidencias` | VARCHAR(64) | — | sí | NULL |
| `decision_previa_id` | UUID | FK | sí | FK, NULL |
| `versiones_listas` | VARCHAR(200) | — | no | — |
| `listas_simuladas` | BOOLEAN | — | sí | NULL |
| `solicitado_por` | VARCHAR(40) | — | no | — |
| `resuelto_por` | UUID | FK | sí | FK, NULL |
| `resuelto_en` | TIMESTAMPTZ | — | sí | NULL |
| `fundamento` | VARCHAR(1000) | — | sí | NULL |
| `clave_idempotencia` | VARCHAR(100) | UQ | no | UQ |
| `creado_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ck_cribado_contraparte_coincidencias_resultado` | CHECK | `coincidencias`, `resultado` |
| `ck_cribado_contraparte_documento` | CHECK | `documento_comparado`, `tipo_contraparte` |
| `ck_cribado_contraparte_fuerza_coincidencia` | CHECK | `coincidencias`, `fuerza` |
| `ck_cribado_contraparte_persona` | CHECK | `tipo_contraparte`, `usuario_id` |
| `ck_cribado_contraparte_resuelto` | CHECK | `resuelto_en`, `resuelto_por`, `resultado` |

## Claves foráneas salientes

| Columna | Referencia a | Módulo | Opcional | Relación |
| --- | --- | :-: | :-: | --- |
| `decision_previa_id` | [[cribado_contraparte]] | 12 | sí | — |
| `resuelto_por` | [[usuario]] | ↗ 01 | sí | [[cribado_contraparte.resuelto_por → usuario]] |
| `usuario_id` | [[usuario]] | ↗ 01 | sí | [[cribado_contraparte.usuario_id → usuario]] |

## Entidades vecinas

[[usuario]]

## Notas del modelo

> MKT Ola 2 (CU-143, D11): cribado de una contraparte
> (socio comercial y su representante) contra las listas.
> No guarda nombres ni documentos: solo el resultado y
> que versiones se consultaron. Una COINCIDENCIA_POTENCIAL
> la resuelve un oficial de cumplimiento (R-UIF-14).
> DESCARTE_VIGENTE: coincide con lo mismo que una persona ya
> descarto (decision_previa_id) y nada cambio (R-UIF-27).
> huella_coincidencias: resumen con clave de lo comparado; no
> permite saber con quien coincidio.

## Ver también

- Justificación de negocio: [[12_cumplimiento_asfi]]
- Diagramas: `docs/entidades/12_cumplimiento_asfi.puml`
- Índice: [[_Entidades]] · [[Index]]
