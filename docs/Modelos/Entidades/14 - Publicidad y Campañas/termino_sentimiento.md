---
tags:
  - entidad
  - modulo/14-publicidad-y-campanas
tabla: termino_sentimiento
clase: TerminoSentimiento
modulo: "14 — Publicidad y Campañas"
clave_primaria: [id]
columnas: 6
fk_salientes: 0
fk_entrantes: 0
append_only: false
---

# `termino_sentimiento`

> Módulo [[14_publicidad_campanas|14 — Publicidad y Campañas]] · clase `TerminoSentimiento`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `termino` | VARCHAR(60) | UQ | no | UQ |
| `polaridad` | VARCHAR(10) | — | no | CK |
| `peso` | SMALLINT | — | no | CK: 1-3 |
| `activo` | BOOLEAN | — | no | — |
| `creado_en` | TIMESTAMPTZ | — | no | — |

## Notas del modelo

> MKT Ola 2 (CU-150, D3): terminos del sentimiento
> por reglas. Catalogo INTERNO PROPUESTO por Claude,
> administrable; no es un lexico oficial (A2-7).

## Ver también

- Justificación de negocio: [[14_publicidad_campanas]]
- Diagramas: `docs/entidades/14_publicidad_campanas.puml`
- Índice: [[_Entidades]] · [[Index]]
