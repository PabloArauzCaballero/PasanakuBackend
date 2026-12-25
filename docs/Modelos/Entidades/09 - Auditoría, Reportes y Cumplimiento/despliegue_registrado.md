---
tags:
  - entidad
  - modulo/09-auditoria-reportes-y-cumplimiento
tabla: despliegue_registrado
clase: DespliegueRegistrado
modulo: "09 — Auditoría, Reportes y Cumplimiento"
clave_primaria: [id]
columnas: 11
fk_salientes: 0
fk_entrantes: 0
append_only: false
---

# `despliegue_registrado`

> Módulo [[09_auditoria_reportes|09 — Auditoría, Reportes y Cumplimiento]] · clase `DespliegueRegistrado`

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `clave_evento` | VARCHAR(120) | UQ | no | UQ |
| `servicio` | VARCHAR(60) | IDX | no | IDX |
| `sha` | VARCHAR(40) | — | sí | NULL |
| `entorno` | VARCHAR(20) | — | no | — |
| `iniciado_en` | TIMESTAMPTZ | — | sí | NULL |
| `terminado_en` | TIMESTAMPTZ | IDX | no | IDX |
| `resultado` | VARCHAR(12) | — | no | CK |
| `desplegado_por` | VARCHAR(120) | — | no | — |
| `origen` | VARCHAR(20) | — | no | CK |
| `registrado_en` | TIMESTAMPTZ | — | no | — |

## Ver también

- Justificación de negocio: [[09_auditoria_reportes]]
- Diagramas: `docs/entidades/09_auditoria_reportes.puml`
- Índice: [[_Entidades]] · [[Index]]
