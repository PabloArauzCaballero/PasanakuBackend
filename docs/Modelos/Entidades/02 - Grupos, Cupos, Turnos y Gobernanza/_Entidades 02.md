---
tags:
  - moc
  - modulo/02-grupos-cupos-turnos-y-gobernanza
modulo: "02 — Grupos, Cupos, Turnos y Gobernanza"
entidades: 27
---

# 02 — Grupos, Cupos, Turnos y Gobernanza · entidades

Las **27 tablas** de este módulo. Justificación de negocio en [[02_grupos_turnos]].

[[_Entidades|← Todas las entidades]] · [[Index]]

| Tabla | Columnas | FK sal. | FK ent. |
| --- | --: | --: | --: |
| [[grupo]] | 27 | 1 | 45 |
| [[alta_grupo]] | 7 | 0 | 0 |
| [[configuracion_grupo]] | 8 | 3 | 0 |
| [[reglamento_grupo]] | 10 | 2 | 1 |
| [[aceptacion_reglamento]] | 7 | 3 | 0 |
| [[historial_estado_grupo]] | 7 | 2 | 0 |
| [[participante]] | 13 | 3 | 23 |
| [[cupo]] | 8 | 2 | 7 |
| [[traspaso_cupo]] | 11 | 4 | 0 |
| [[solicitud_retiro]] | 10 | 2 | 0 |
| [[solicitud_ingreso]] | 15 | 4 | 0 |
| [[decision_ingreso]] | 16 | 0 | 0 |
| [[sustitucion_administrador]] | 10 | 0 | 0 |
| [[enlace_grupo]] | 8 | 2 | 1 |
| [[invitacion]] | 16 | 3 | 0 |
| [[periodo]] | 14 | 1 | 6 |
| [[turno]] | 10 | 3 | 2 |
| [[sorteo_turnos]] | 14 | 2 | 0 |
| [[snapshot_sorteo]] | 10 | 0 | 0 |
| [[calificacion_turno]] | 13 | 3 | 0 |
| [[dia_no_habil]] | 5 | 1 | 0 |
| [[postulacion_emparejamiento]] | 11 | 1 | 1 |
| [[criterio_emparejamiento]] | 8 | 0 | 1 |
| [[propuesta_grupo]] | 10 | 2 | 1 |
| [[propuesta_postulacion]] | 4 | 2 | 0 |
| [[acuerdo]] | 16 | 2 | 7 |
| [[voto_participante]] | 7 | 2 | 0 |
