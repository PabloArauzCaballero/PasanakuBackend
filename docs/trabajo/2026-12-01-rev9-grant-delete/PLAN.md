# Plan — Revisión estricta de `claude/mvp-ejec9-grant-delete` (B-08)

- Fecha: 2026-12-02 · Repos: PasanakuBackend (solo docs) · Predecesor: ejec9 (cabeza `711afde2`)
- Resultado observable: la orquestadora lee en `INFORME.md` un veredicto por ítem (PASS/FAIL/BLOCKED) con salida literal
  reproducida por esta sesión, y hallazgos R9-NN con severidad, archivo:línea, reproducción y corrección.
- Kill-test: un ítem del INFORME sin salida literal propia, o que copie la evidencia de ejec9 sin re-ejecutarla.

## Alcance
- IN: lectura y re-ejecución (generador, aplicación de `sql/`, tests de integración con rol real, consultas a base).
  Pruebas temporales (mutación del guardia, pruebas adversarias) en copia de trabajo, revertidas, guardadas como `.txt`.
- OUT: corregir código de producto, esquema o tests de ejec9. Push solo de `docs/trabajo/2026-12-01-rev9-grant-delete/`.
- Ambigüedades: ninguna al abrir.

## H1 — Informe de revisión
**CA:** Dado el diff ejec9 vs `origin/dev`, cuando se re-ejecutan los 8 ítems del pedido, entonces cada uno tiene veredicto con salida literal.
**DoD:** INFORME.md + evidencia/ en disco y pusheados; mensaje a la orquestadora.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | (1) Clasificar las 4 tablas con DELETE: modelo y uso (91.1.3, 91.4.2, auditoría de `rol_permiso`) | veredicto por tabla con archivo:línea | `grep`/lectura citada en INFORME | HECHO |
| H1.S1.M2 | (2) Guardia del generador aborta con tabla append-only e inexistente | exit≠0 con mensaje | `python3 scripts/generar_ddl.py` con mutación temporal → evidencia | HECHO |
| H1.S1.M3 | (4) Deriva 0 + aplicar ×2 en base existente (dev) y nueva | EXIT=0 ×4, `git diff` vacío tras regenerar | `psql -f sql/aplicar.sql` ×2 ×2 | HECHO |
| H1.S1.M4 | (3) Tests rol real rojo (dev sql) → verde (rama) | rojo con sql de dev, verde con sql de rama | `gradlew … integrationTest --rerun --tests …` | HECHO |
| H1.S1.M5 | (5) ATQ-7: titular ve la suya, otro no, nadie escribe | consultas con rol real | `psql` SET ROLE + test 3/3 | HECHO |
| H1.S1.M6 | (6) Muestra de los 8 ON CONFLICT DO UPDATE | UPDATE concedido y no append-only | `psql has_table_privilege` | HECHO |
| H1.S1.M7 | (7) Bucle infinito de cola_envio y fallo de commit | lectura + caracterización | código citado + test temporal | HECHO |
| H1.S1.M8 | (8) Palabras del reporte vs evidencia | lista de sobre-afirmaciones | INFORME | HECHO |
| H1.S1.M9 | INFORME + REPORTE + push + mensaje | archivos en remoto | `git push` exit 0 | HECHO |

## H2 — Segunda vuelta (ejec9 @ 86e6e903, pedido de la orquestadora 01:48)
**CA:** Dado el diff 711afde2..86e6e903, cuando se re-ejecutan R9-01..R9-06, B-24, B-25, ci_pasos.sh y regresión, entonces cada uno tiene veredicto con salida literal.
**DoD:** sección «Segunda vuelta» en INFORME + push + mensaje ≤10 líneas. Revisión en worktree aparte (`../rev9-wt`, detached en 86e6e903); la rama rev9 sigue solo con docs.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | R9-01: historización + todos los lectores del puntaje | ningún lector recibe varias filas | grep lectores + test con rol real | HECHO |
| H2.S1.M2 | R9-02/B-24: veneno, muerte entre envío y marca, concurrencia | bueno 1 vez, veneno a cola muerta con misma clave | test veneno + caracterización | HECHO |
| H2.S1.M3 | B-25: DespachoDeLaCola | @Scheduled+@SchedulerLock, propiedad, 4 particiones | lectura + test | HECHO |
| H2.S1.M4 | R9-03/R9-04/R9-06 | guardia aborta con NO_BORRABLES; snapshot sin UPDATE | mutación + psql | HECHO |
| H2.S1.M5 | Aplicar ×2, deriva, ci_pasos.sh, regresión --rerun-tasks | EXIT=0 | salidas | HECHO |
| H2.S1.M6 | Informe + push + mensaje | remoto | git push | HECHO |

## H3 — Tercera pasada (ejec9 @ fd5b6edc, código 91442aad)
**CA:** R9-07, R9-08, R9-09 re-ejercitados con mis pruebas adversarias; ci_pasos.sh y regresión --rerun-tasks con salida.
**DoD:** sección «Tercera pasada» + push + mensaje ≤6 líneas. **Estado:** HECHO

| ID | Microtarea | DoD | Estado |
|---|---|---|---|
| H3.S1.M1 | R9-08: reescritura 12→99 con BACKOFFICE/sistema rechazada | psql | HECHO |
| H3.S1.M2 | R9-07: INSERT en cola muerta fallido (B/F/G) | prueba adversaria | HECHO |
| H3.S1.M3 | R9-09: proveedor lento con reserva corta → 1 envío por mensaje | prueba adversaria (E) | HECHO |
| H3.S1.M4 | Aplicar ×2, deriva, ci_pasos.sh, regresión --rerun-tasks | salidas | HECHO |
| H3.S1.M5 | Informe + push + mensaje | git push | HECHO |

## H4 — Cuarta pasada (ejec9 @ 3c74ee5c, código c10d8cde)
**CA:** R9-10 (gauge + log sin datos personales), R9-11 (contrato), R9-12 (el test falla si se cambia un id) verificados; ci_pasos.sh y regresión de notificaciones y transparencia.
**DoD:** sección «Cuarta pasada» + push + mensaje ≤4 líneas. **Estado:** HECHO

| ID | Microtarea | DoD | Estado |
|---|---|---|---|
| H4.S1.M1 | R9-10: log/métrica sin PII y gauge=1 con el veneno | lectura + test | HECHO |
| H4.S1.M2 | R9-12: mutación (quitar el trigger) → el test falla | gradle | HECHO |
| H4.S1.M3 | ci_pasos.sh + regresión notificaciones/transparencia | salidas | HECHO |
| H4.S1.M4 | Informe + push + mensaje | git push | HECHO |
