# Reporte — REV10 · revisión de `claude/mvp-ejec10-entregas-stepup` (66a6bcc7)

> **AVANCE: 27 / 28 — 96,4 %.** 5.ª pasada (5d022fee) A MEDIAS por parada: veredicto parcial **FAIL** — R10-21/22 cerrados; R10-23 sigue abierto (TIMEOUT grabado FALLIDO); R10-25 Baja. Ver [INFORME.md](./INFORME.md).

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

### 2.ª pasada (head ced6d9ea)

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H2.S1.M1 | Regresión entregas | `./gradlew :servicios:entregas:check webTest integrationTest testBarrido --rerun-tasks` | PASS 130/61/87/2 · `evidencia/r7-regresion-entregas-ced6d9ea.txt` |
| H2.S1.M2 | Regresión núcleo | ídem nucleo-financiero | PASS 527/111/118/4 · `evidencia/r8-regresion-nucleo-ced6d9ea.txt` |
| H2.S1.M3 | `ci_pasos.sh` | `bash ci_pasos.sh` | PASS «FALLOS: ninguno» · `evidencia/r9-ci-pasos-ced6d9ea.txt` |
| H2.S2.M1 | 6 ataques a R10-01/02 con rol real | `integrationTest --tests '*CURev10bAtaquesTest*'` | 5 bloqueados, A4 paga → R10-14 · `evidencia/r6-ataques-2a-pasada.txt` |
| H2.S2.M2 | Cierres R10-03…11 y consumidores | lectura + regresión | ver tabla de estado en INFORME |
| H2.S3.M1 | INFORME y reporte actualizados, push, aviso | `git ls-remote origin claude/mvp-rev10-entregas` | PASS |

### 3.ª pasada (head 2d8b04b9)

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H3.S1.M1 | Corrección R10-14 sobre una base con historia, dos corridas | `psql -f sql/aplicar.sql` ×2 sobre una base de `origin/dev` | PASS idempotente; R10-18 · `evidencia/r10-…` |
| H3.S1.M2 | Arranque con config inválida/vacía | `ENTREGAS_STEP_UP_EXIGIDO_DESDE=… gradlew integrationTest --tests '*ArranqueTest*'` | PASS (falla el arranque) · `evidencia/r12-…` |
| H3.S1.M3 | GET estado-de-las-firmas: PII y rol | lectura del contrato + `EstadoDeLasFirmasWebTest` | PASS |
| H3.S1.M4 | DDL sobre `aportes` | `git diff origin/dev 2d8b04b9 -- sql/` | PASS (R10-19 Info) |
| H3.S1.M5 | Regresión ×2 `--rerun-tasks` + `ci_pasos.sh` | gradle + `bash ci_pasos.sh` | PASS 133/61/89/2 · 527/111/118/4 · «FALLOS: ninguno» · `evidencia/r11-…` |
| H3.S2.M1 | INFORME/REPORTE, push, aviso | `git ls-remote` | PASS |

| H3.S3.M1 | Adenda fb433aa1: control de operador y 32 pruebas | rojo con el control anulado / verde; conteo de aserciones; regresión; ci | PASS · `evidencia/r13-fb433aa1-actor-operador.txt` |

| H4.S1.M1 | 4.ª pasada 93fccb49: carreras ×15, anulación con evidencia real, aserciones H10, regresión ×2, ci | gradle + reproducciones temporales | FAIL del producto (R10-21/22/23) · `evidencia/r14-…`, `r16-…` |

## A medias
### H5.S1.M1 — 5.ª pasada sobre 5d022fee (detenida por pedido del usuario)
- Qué anda: anulación con evidencia de la identidad real, ataques de pendiente/pago tardío/idempotencia, regresión ×2, ci (salidas en `evidencia/r18`, `r20`).
- Qué no anda: R10-23 sigue abierto (hallazgo del producto).
- Qué falta exactamente: comparar las aserciones de las pruebas cambiadas, revisar el ejemplo retirado de `aportes` y el mensaje final a la orquestadora con el veredicto definitivo.
- Dónde quedó: rama `claude/mvp-rev10-entregas`, solo docs.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Reproducción en runtime de R10-03 (evidencia cruzada entre servicios) y R10-07 (TEST) | BLOQUEADO | stack con identidad + entregas + núcleo con un JWKS común / acceso al servidor TEST |
| Runtime de R10-15 y del corte del 15-12 | BLOQUEADO | identidad emitiendo step-up v2 (carril de identidad) |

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
- 2.ª pasada: la primera corrida de ataques usó un emisor con contexto PARTICIPANTE y dio AP-CU28-02 por RLS (no ve la cuenta);
  se descartó y se repitió con contexto BACKOFFICE. La corrida de ataques pisó los XML de `integrationTest`; el conteo 130 de
  `r7` se leyó antes. El trabajo de la 2.ª pasada se hizo en un worktree del head revisado, en el scratchpad.
- La prueba de reproducción se tuvo que nombrar `CURev10ReproTest` para entrar en el filtro `**/CU*Test.class` de
  `integrationTest`; se copió a `servicios/entregas/src/test/...`, se corrió y se **borró** (no está en el commit).
- `generateJooq` necesita una base viva en 5433: se levantó `postgres:16` (`pg-rev10`) con `sql/aplicar.sql`.

## Riesgos residuales
- Mientras R10-01 + R10-02 sigan abiertos, la emisión manual de desembolsos permite el desvío del pozo por una sola persona.

## Decisiones y ambigüedades
- Severidad de R10-01 como Bloqueante aunque sea preexistente: el trabajo revisado declara cerrada la separación de
  funciones y R10-01 la anula. A confirmar por Pablo.
- R10-06: se trató como Alta porque el endpoint se publicó con la decisión pendiente. A confirmar por Pablo / dueño de `grupos`.
