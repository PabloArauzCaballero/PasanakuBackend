# Reporte — Revisión estricta de `claude/mvp-ejec9-grant-delete` (rev9)

> **AVANCE: 24 / 24 — 100 %.** 4.ª pasada (ejec9 @ 3c74ee5c, código c10d8cde): **APROBADO, sin observaciones abiertas** — R9-10 (métrica y log solo con conteos, sin datos personales), R9-11 (contrato del adaptador), R9-12 (la mutación sin el trigger pone el test en rojo). ci_pasos.sh FALLOS: ninguno; regresión notificaciones + transparencia --rerun-tasks 299 / 0 fallos.

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Informe: [INFORME.md](./INFORME.md) · Rama: `claude/mvp-rev9-grant-delete` (solo docs)
- Peldaño de evidencia de la revisión: `TESTED` (todo re-ejecutado por esta sesión: generador, aplicación, tests
  con rol real rojo→verde, regresión, consultas psql con rol real). No se levantó ningún servicio por HTTP.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Clasificación de las 4 tablas con DELETE | lecturas citadas en INFORME §1 | FAIL en `puntaje_reputacion`/`componente_score` (R9-01) |
| H1.S1.M2 | Guardia del generador con mutaciones | `python3 scripts/generar_ddl.py` con BORRABLES mutado | PASS, exit 1 en 4 casos — `evidencia/r9-m2-guardia.txt` |
| H1.S1.M3 | Aplicar ×2 (existente y nueva) + deriva | `psql -f sql/aplicar.sql` ×2 ×2; regenerar; verificadores | PASS — `r9-m3-aplicar-x2.txt`, `r9-m3-verificadores.txt` |
| H1.S1.M4 | Rojo (sql dev) → verde (sql rama) con rol real | `./gradlew …integrationTest --rerun --tests …` | PASS — `r9-m4-rojo-sql-dev.txt`, `r9-m4-verde-sql-rama.txt` |
| H1.S1.M5 | ATQ-7 con rol real en psql | `psql -f atq7.sql` | PASS titular/otro; R9-04 — `r9-m5-atq7-psql.txt` |
| H1.S1.M6 | 8 ON CONFLICT DO UPDATE | grep propio + `has_table_privilege` | PASS — `r9-m6-on-conflict.txt` |
| H1.S1.M7 | Bucle de `cola_envio` con el GRANT | prueba temporal `CU83Rev9VenenoTest` | FAIL (bucle reproducido) — `r9-m7-veneno.txt` |
| H1.S1.M8 | Palabras del reporte vs evidencia | INFORME §8 | 2 afirmaciones falsas |
| H1.S1.M9 | Regresión 4 módulos + informe + push + mensaje | `./gradlew … test integrationTest --rerun` | 1.105 tests, 0 fallos — `r9-m9-regresion.txt` |

| H2.S1.M1 | R9-01: lectores del puntaje | grep + psql | PASS (2 lectores, ambos filtran el vigente); R9-08 nuevo — `r9b-historia-puntaje-psql.txt` |
| H2.S1.M2 | R9-02/B-24 adversario (veneno, muerte, concurrencia, reserva) | prueba temporal `CU83Rev9AdversarioTest` | A/C/D PASS; E, F, G → R9-09, R9-07 — `r9b-cu83-adversario.txt` |
| H2.S1.M3 | B-25 `DespachoDeLaCola` | lectura + `CU83VenenoRolRealTest` | PASS (con R9-07) |
| H2.S1.M4 | R9-03/R9-04/R9-06 | mutaciones del guardia + psql | PASS / PASS / aceptado — `r9b-guardia.txt` |
| H2.S1.M5 | Aplicar ×2 (3 bases), deriva, `ci_pasos.sh`, regresión `--rerun-tasks` | ver evidencia | PASS; `FALLOS: ninguno`; 1.111 tests 0 fallos (en serie) — `r9b-aplicar-x2.txt`, `r9b-ci-pasos.txt`, `r9b-regresion.txt` |
| H2.S1.M6 | Informe 2.ª vuelta + push + mensaje | `git push` | PASS |

| H3.S1.M1 | R9-08 reescritura 12→99 con BACKOFFICE/sistema/CUMPLIMIENTO | psql | PASS, rechazada — `r9c-historia-puntaje-psql.txt` |
| H3.S1.M2 | R9-07 INSERT en cola muerta fallido (B/F/G) | prueba adversaria temporal | PASS — `r9c-cu83-adversario.txt` |
| H3.S1.M3 | R9-09 proveedor lento con reserva vencida (E) | ídem | PASS, 5 salidas / 5 envíos |
| H3.S1.M4 | Aplicar ×2 (3 bases), deriva, ci_pasos.sh, regresión --rerun-tasks | ver evidencia | PASS — `r9c-aplicar-x2.txt`, `r9c-ci-pasos.txt`, `r9c-regresion.txt` |
| H3.S1.M5 | Informe 3.ª pasada + push + mensaje | `git push` | PASS |

| H4.S1.M1 | R9-10 log/métrica sin datos personales; gauge = 1 con el veneno | lectura + `CU83VenenoRolRealTest` | PASS |
| H4.S1.M2 | R9-12 mutación: sin el trigger el test falla | gradle con sql mutado | PASS — `r9d-mutacion-r9-12.txt` |
| H4.S1.M3 | ci_pasos.sh + regresión notificaciones/transparencia | ver evidencia | PASS — `r9d-ci-pasos.txt`, `r9d-regresion.txt` |
| H4.S1.M4 | Informe 4.ª pasada + push + mensaje | `git push` | PASS |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| ninguno | — | — |

## Evidencia
Índice en `evidencia/`: `r9-m2-guardia.txt` · `r9-m3-aplicar-x2.txt` · `r9-m3-verificadores.txt` ·
`r9-m4-rojo-sql-dev.txt` · `r9-m4-verde-sql-rama.txt` · `r9-m5-atq7-psql.txt` · `r9-m6-on-conflict.txt` ·
`r9-m7-veneno.txt` · `r9-m7-CU83Rev9VenenoTest.java.txt` · `r9-m9-regresion.txt`. Salidas literales en INFORME §2–§9.

## No cubierto
- 2.ª vuelta: recálculo concurrente de CU-71; `DespachoDeLaCola` encendido con Spring + ShedLock reales; deduplicación por clave en un proveedor real.
- Ningún servicio por HTTP; outbox → Kafka → bitácora no ejercitado.
- CU-135 con cuatro ojos con rol real; deriva base ↔ jOOQ como herramienta; deduplicación del proveedor real.

## Desvíos del plan
- 3.ª pasada: una aplicación sobre `r9b_n2` falló por una fixture sintética mía (FK desactivada en la 2.ª vuelta); se borró y se repitió (DATA, no producto).
- 2.ª vuelta revisada en un worktree aparte (`../rev9-wt`, detached en 86e6e903) para no mezclar código de ejec9 en
  la rama rev9 (un merge local se deshizo antes de publicar). `ci_pasos.sh` se tomó de `claude/mvp-ejec7-importe-con-moneda`.
- Regresión conjunta con `--rerun-tasks` falló en compilación (ENVIRONMENT, ver INFORME §2.5); se repitió en serie por módulo.
- `generateJooq` exige base viva en `127.0.0.1:5433`; se usó `BD_URL_ADMIN` apuntando a la base local descartable.
- Un caso del guardia (clave duplicada en el dict) se repitió con otra tabla: defecto de la prueba, no del guardia.
- La regresión no estaba en el pedido; se corrió para no heredar la cifra de ejec9.

## Riesgos residuales
- Si se fusiona tal cual: soporte/sistema borran en producción la explicación de puntajes anteriores (R9-01);
  CU-83, cuando se cablee, reenvía sin fin ante un ítem que falla (R9-02).

## Decisiones y ambigüedades
- Severidad de R9-01 como Alta (no Bloqueante): el código ya borraba en `dev`; el GRANT lo vuelve efectivo con el
  rol real. Confirmar con la orquestadora/Pablo si se exige sacarlo antes del merge.
- R9-04 se marca preexistente: lo expone ATQ-7, no lo introduce.
