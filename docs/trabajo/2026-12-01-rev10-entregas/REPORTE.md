# Reporte — REV10 · revisión de `claude/mvp-ejec10-entregas-stepup` (66a6bcc7)

> **AVANCE: 13 / 13 — 100 %.** Veredicto de la revisión: **FAIL** (1 Bloqueante, 3 Alta). Ver [INFORME.md](./INFORME.md).

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-rev10-entregas` (solo docs, desde 66a6bcc7)
- Peldaño de evidencia de la revisión: `TESTED` (suites reproducidas + pruebas de reproducción propias con rol real);
  dos hallazgos (R10-03, R10-07) quedan confirmados por lectura y BLOCKED en runtime.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Regresión entregas `--rerun-tasks` reproducida | `./gradlew :servicios:entregas:check webTest integrationTest testBarrido --rerun-tasks` | PASS 112/58/85/2 · `evidencia/r1-regresion-entregas.txt` |
| H1.S1.M2 | Regresión núcleo `--rerun-tasks` reproducida | ídem nucleo-financiero | PASS 524/109/118/4 · `evidencia/r5-regresion-nucleo.txt` |
| H1.S1.M3 | `ci_pasos.sh` de ejec7 | `bash ci_pasos.sh` | PASS «FALLOS: ninguno» · `evidencia/r4-ci-pasos.txt` |
| H1.S1.M4 | B-33 sobre logs reales | `grep` sobre XML de la corrida | PASS 0 coincidencias · `evidencia/r2-b33-grep.txt` |
| H1.S2.M1 | Separación de funciones | prueba de reproducción con rol real | FAIL del producto → R10-01 · `evidencia/r3-repro.txt` |
| H1.S2.M2 | Step-up | lectura + suites | FAIL parcial → R10-03, R10-04, R10-07, R10-08 |
| H1.S2.M3 | mi-cobro + política RLS | lectura + suites (rol real) | PASS (R10-10 Baja) |
| H1.S2.M4 | retiros por id | lectura + suites (rol real) | PASS (R10-11 Baja) |
| H1.S2.M5 | refondeo | prueba de reproducción | FAIL → R10-05 |
| H1.S2.M6 | compatibilidad de contratos | `git diff origin/dev...HEAD -- *.yaml` | FAIL redacción → R10-09 |
| H1.S2.M7 | palabras del reporte y B-48 | lectura + reproducción | FAIL → R10-02, ítem 9 |
| H1.S3.M1 | INFORME + este reporte | `python3 .claude/hooks/report_gate.py --self-test` | PASS |
| H1.S3.M2 | push + aviso a la orquestadora | `git ls-remote origin claude/mvp-rev10-entregas` | PASS |

(Los «FAIL» de la tabla son veredictos sobre el producto revisado; la microtarea de revisión quedó HECHA.)

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Reproducción en runtime de R10-03 (evidencia cruzada entre servicios) y R10-07 (TEST) | BLOQUEADO | stack con identidad + entregas + núcleo con un JWKS común / acceso al servidor TEST |

## Evidencia
Índice: `r1-regresion-entregas.txt` · `r2-b33-grep.txt` · `r3-repro.txt` · `r3-repro-fuente.java.txt` · `r4-ci-pasos.txt` · `r5-regresion-nucleo.txt`.

```text
REV10 B-48 · verificar(metodo=DECLARACION_TITULAR) por el PROPIO titular -> estado=VERIFICADA
REV10 R10-01 · orden=2b13e811-… estado=ENVIADA_A_PROVEEDOR esNueva=true · titular de la cuenta destino == emisor? true · == beneficiario? false
REV10 R10-05 · dos refondeos del mismo pedido (sin clave en el caso de uso) -> eventos pozo_refondeado=2 confirmado=5500.00
```

## No cubierto
Ver la sección homónima del INFORME (R10-03/R10-07 en runtime, casos `alg=none`/`iss` sin test dedicado, `grupos` real).

## Desvíos del plan
- La prueba de reproducción se tuvo que nombrar `CURev10ReproTest` para entrar en el filtro `**/CU*Test.class` de
  `integrationTest`; se copió a `servicios/entregas/src/test/...`, se corrió y se **borró** (no está en el commit).
- `generateJooq` necesita una base viva en 5433: se levantó `postgres:16` (`pg-rev10`) con `sql/aplicar.sql`.

## Riesgos residuales
- Mientras R10-01 + R10-02 sigan abiertos, la emisión manual de desembolsos permite el desvío del pozo por una sola persona.

## Decisiones y ambigüedades
- Severidad de R10-01 como Bloqueante aunque sea preexistente: el trabajo revisado declara cerrada la separación de
  funciones y R10-01 la anula. A confirmar por Pablo.
- R10-06: se trató como Alta porque el endpoint se publicó con la decisión pendiente. A confirmar por Pablo / dueño de `grupos`.
