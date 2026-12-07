# Reporte — Conciliación de planes viejos (2026-12-07)

> **AVANCE: 8 / 8 — 100,0 %.** (`plan_status.py` de esta carpeta.) De las filas del encargo: 25 pasaron a HECHO o DESCARTADO con evidencia literal, 5 siguen abiertas con su texto actualizado (decisión de Pablo, E2E contra TEST, traza 98.8.5, inserción del botón de chat).

- Fecha: 2026-12-07 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/conciliacion-planes-20261207` (desde `origin/dev`)
- Peldaño de evidencia: documentación y plan = `VERIFIED` por comando; código (`SnapshotRepositorio`) = `TESTED` contra PostgreSQL 16 real (suite del módulo, matriz negativa y mutación). Sin E2E de UI: no hay superficie visual.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | OLA-2/L4 y OLA-2/PLAN conciliadas con los check-runs reales | `gh api commits/<sha>/check-runs` | PASS · [ci-merges-marketplace.txt](evidencia/ci-merges-marketplace.txt) |
| H1.S1.M2 | `verificar_criterios` re-ejecutado | `python3 scripts/verificar_criterios.py` | EXIT 0 · [h1s3m2](evidencia/h1s3m2-verificar-criterios.txt) |
| H1.S1.M3 | OLA-3/L2 y L3 al día | lectura + `grep` | texto actualizado (siguen abiertas, ver A medias) |
| H1.S1.M4 | mvp H2.S1.* | `plan_status.py` + `merge-base --is-ancestor` | 14 filas HECHO · [mvp-h2s1-veredictos.txt](evidencia/mvp-h2s1-veredictos.txt) |
| H1.S1.M5 | ejec5 H1.S1.M4 | `gradlew :servicios:grupos:webTest/integrationTest` dirigidos | DESCARTADO por decisión vigente · [sorteo-grupos](evidencia/ejec5-h1s1m4-sorteo-grupos.txt) |
| H1.S1.M6 | ejec10 H4.S1.M2, H15.S4.M2, H17.S3.M2 | `dart analyze` Flutter 3.44.8, `ci_pasos.sh`, gradle `--rerun-tasks` | 0 errores, 15/15, 0 fallos · [dart](evidencia/h4s1m2-dart-analyze-entregas.txt), [ci_pasos](evidencia/h15s4m2-ci-pasos.txt), [núcleo](evidencia/h17s3m2-nucleo.txt), [entregas](evidencia/h17s3m2-entregas.txt), [esquema ×2](evidencia/h17s3m2-esquema-x2.txt) |
| H1.S2.M1 | ejec6 H6.S2.M3: `SnapshotRepositorio` lee bajo `lectura_por_titular`, sin `comoSistema` | `gradlew :servicios:transparencia:integrationTest --rerun` | 172 tests / 0 fallos · mutación sin política: 4 rojos · [integrationTest](evidencia/h6s2m3-integrationTest.txt), [mutación](evidencia/h6s2m3-mutacion-sin-politica.txt) |
| H1.S3.M1 | Reporte, push y PR a `dev` | `gh api` | ver PR |

## Tabla fila → antes → después → evidencia
| Fila | Antes | Después | Evidencia |
|---|---|---|---|
| marketplace OLA-2/L4 H1.S0.M4, H1.S6.M4, H2.S2.M3 | HECHO en `dev` (el encargo las daba por viejas) | HECHO, reverificadas | ci-merges-marketplace.txt |
| OLA-2/L2 H1.S3.M2 | HECHO | HECHO, `verificar_criterios` re-ejecutado EXIT 0 | h1s3m2-verificar-criterios.txt |
| OLA-2/L2 H2.S1.M3, H2.S1.M12 | HECHO | sin cambio | — |
| OLA-2/L2 H2.S1.M11 | A MEDIAS | A MEDIAS (DECISION_REQUIRED de Pablo; no hay columna `motivo`) | grep en `sql/10_tablas` |
| OLA-3/L2 H3.S2.M8 | A MEDIAS | A MEDIAS, cuatro respuestas al día | — |
| OLA-3/L3 H3.S3.M7 | TODO (esperaba Ola 1) | TODO, ya sin dependencia | grep del botón |
| OLA-2/PLAN H2.S4.M5, H2.S6.M6 | A MEDIAS | A MEDIAS, texto al día | ci-merges-marketplace.txt |
| mvp H2.S1.M1,3,5,6,7,9,10,11,13,16,17,20,22,23 | A MEDIAS | HECHO | mvp-h2s1-veredictos.txt |
| mvp H3.S2.M4 | falso TODO por el texto «Todo verde» | DESCARTADO (ya era), texto reescrito | `plan_status.py` |
| ejec5 H1.S1.M4 | A MEDIAS | DESCARTADO | ejec5-h1s1m4-sorteo-grupos.txt |
| ejec10 H4.S1.M2 / H15.S4.M2 / H17.S3.M2 | A MEDIAS | HECHO | ver arriba |
| ejec10 H17.S1.M1 | falso TODO por «TODO OK» | HECHO (texto reescrito) | `plan_status.py` |
| ejec6 H6.S2.M3 | BLOQUEADO | HECHO | h6s2m3-*.txt |

## A medias
### OLA-2/L2 H2.S1.M11 — motivo al RECHAZAR
- Qué anda: `solicitadoEn`, 503, mutantes M4/M5/M14. Qué no anda: `motivo` se ignora. Qué falta: columna en `instrumento_fondeo` desde la fuente única (`DECISION_REQUIRED`, Pablo). Dónde quedó: `dev`, sin cambios.
### OLA-3/L2 H3.S2.M8 — traza distribuida 98.8.5
- Qué anda: CI, suites, p95, Kafka caído y duplicado. Qué no anda: no hay traza con `correlationId` en collector. Qué falta: levantar Collector + Tempo, disparar un mensaje y pegar la traza. Dónde quedó: `dev`, sin cambios.
### OLA-2/PLAN H2.S4.M5 y H2.S6.M6 — E2E contra TEST
- Qué anda: vitest y E2E contra doble; #637 en `dev`. Qué no anda: E2E contra TEST sin correr. Qué falta: `yarn workspace @aportaya/portal-socios test:e2e:test-env` con `PORTAL_TEST_*` (solo en el VPS). Dónde quedó: `dev`.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| OLA-3/L3 H3.S3.M7 | TODO | PR aparte de Flutter: insertar `BotonEscribirAlSocio` y su test (fuera de alcance de esta conciliación) |
| mvp H3.S3.M6, H3.S3.M9 | TODO | las lleva otra sesión (no tocadas) |

## Evidencia
Carpeta [`evidencia/`](evidencia/). Salidas clave: `h6s2m3-integrationTest.txt` (BUILD SUCCESSFUL, 172 tests / 0 fallos), `h15s4m2-ci-pasos.txt` («FALLOS: ninguno»), `h17s3m2-conteos-nucleo.txt` (test 145 · webTest 154 · integrationTest 642 · contractTest 12 · testBarrido 4, 0 fallos), `h17s3m2-esquema-x2.txt` (aplicar ×2 exit 0, humo OK=166 FALLA=0).

## No cubierto
- Deriva contra las entidades del ORM (97.2) no se corrió; el cambio de código no toca esquema.
- `ciclo_central_recorrido.py` sobre el stack completo no se re-ejecutó.
- Las filas mvp H2.S1.* se cerraron por veredictos de revisora ya registrados + planes de EJEC al 100 % + integración en `dev`; no se repitió cada prueba de las EJEC (solo las de EJEC-10 y H6.S2.M3). El veredicto de REV-4 es «APROBADO CON OBSERVACIONES».
- `dart analyze` deja 1 warning `unused_import` en código generado.
- Verificación de acceso: la política cubre lectura; las pruebas de transparencia con rol real cubren titular, otro usuario, escritura y append-only.

## Desvíos del plan
- Varias filas del encargo ya estaban HECHO en `dev`; solo se reverificaron.
- Flutter 3.44.8 se instaló fuera del repo (`/tmp`) para `dart analyze`.

## Riesgos residuales
- Un segundo `plan_status.py` cuenta como TODO cualquier texto con «TODO OK»/«Todo verde»; se reescribieron dos filas, el parser sigue frágil.

## Decisiones y ambigüedades
- ejec5 H1.S1.M4 → DESCARTADO en vez de HECHO: la fila pide el sorteo, que ya no existe por decisión previa (ejec3 H1.S1.M4, ADR-059/P-19). Confirmar con Pablo si prefiere otra marca.
- mvp H2.S1.M10/M17 se cerraron con la observación de REV-4 registrada; confirmar con la orquestadora.
