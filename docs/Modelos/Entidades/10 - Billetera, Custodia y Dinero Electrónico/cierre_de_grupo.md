---
tags:
  - entidad
  - modulo/10-billetera-custodia-y-dinero-electronico
tabla: cierre_de_grupo
modulo: "10 — Billetera, Custodia y Dinero Electrónico"
clave_primaria: [id]
columnas: 8
fk_salientes: 0
fk_entrantes: 0
append_only: false
---

# `cierre_de_grupo`

> Módulo [[10_billetera_custodia|10 — Billetera, Custodia y Dinero Electrónico]]

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `grupo_id` | UUID | UQ | no | polimorfica |
| `estado` | VARCHAR(20) | — | no | CK |
| `aviso` | JSONB | — | no | — |
| `queda_sin_dueno` | DECIMAL(14,2) | — | no | CK: >= 0 |
| `moneda` | CHAR(3) | — | no | — |
| `recibido_en` | TIMESTAMPTZ | — | no | — |
| `revisado_en` | TIMESTAMPTZ | — | no | — |

## Reglas del catálogo

> Declaradas en [[Restricciones]], no en el modelo. El nombre es el que devuelve la base al rechazar.

| Regla | Tipo | Columnas |
| --- | :-: | --- |
| `ix_cierre_de_grupo_por_mirar` | INDEX parcial | `recibido_en`, `id` |
| `uq_cierre_de_grupo_grupo` | UNIQUE | `grupo_id` |

## Ver también

- Justificación de negocio: [[10_billetera_custodia]]
- Diagramas: `docs/entidades/10_billetera_custodia.puml`
- Índice: [[_Entidades]] · [[Index]]
