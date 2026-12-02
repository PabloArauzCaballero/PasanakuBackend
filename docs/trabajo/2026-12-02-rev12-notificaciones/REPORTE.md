# Reporte — REV-12 4.ª pasada (sobre la 3.ª)

> **AVANCE: 11 / 11 — 100 %.** (5 de la 3.ª pasada + 6 de la 4.ª.) Veredicto de la revisión 4.ª pasada: **PASS (0 Alta · 0 Media · 1 Baja abierta R12-19, registrada)**, ver [INFORME.md](./INFORME.md).

- 4.ª pasada: 2026-12-02 · EJEC-12 @ `735fa3136` · Rama: `claude/mvp-rev12-notificaciones` (solo `docs/`).
- Peldaño: revisión con ejecución real (10 corridas, regresión 271/0, ci_pasos 15/15, control rojo por mutación revertida).

## Completado (4.ª pasada)
| ID | Qué | Comando | Resultado |
|---|---|---|---|
| P4.M1 | Diff H9 vs causa §3; sin timeouts/reintentos/aserciones tocados | `git diff 5c8a01621 735fa3136` | PASS → INFORME §4.1 |
| P4.M2 | R12-18 ×10 | `./gradlew :plataforma:comun-mensajeria:test --tests ...ColaMuertaSinAutoCreateKafkaTest --rerun-tasks` ×10 | 10/10 verde → evidencia/p4-s1 |
| P4.M3 | Regresión entera | `./gradlew {comun-mensajeria,notificaciones}:{...} --rerun-tasks --continue` | BUILD SUCCESSFUL, 271/0 → evidencia/p4-s2 |
| P4.M4 | ci_pasos | `COLA=3 bash ci_pasos.sh` | 15/15 exit=0, «FALLOS: ninguno» → evidencia/p4-s4 |
| P4.M5 | Control rojo R12-21 a/b | mutación temporal + `./gradlew :servicios:notificaciones:integrationTest --tests '*CU80CanalesTest*'` | mutado 7/2 fallos (las dos nuevas); revertido 7/0 → evidencia/p4-s3 |
| P4.M6 | INFORME 4.ª pasada | push sin force | escrito |

## A medias (4.ª pasada)
ninguna

## Pendiente (4.ª pasada)
ninguna de la revisora. R12-19 (Baja) sigue abierto del lado de EJEC-8 (prueba productora del pacto).

## Desvíos del plan (4.ª pasada)
- El primer bucle de 10 corridas se cortó por el tope de 10 min del proceso en segundo plano tras la corrida 1 (verde);
  las corridas 2..10 se relanzaron con un tope mayor y contando las re-búsquedas. No se descartó ninguna corrida roja.

## Riesgos residuales (4.ª pasada)
R12-20 sigue siendo comportamiento del producto (traba por oyente si falta una DLT), ahora documentado y mitigado por
`crear-topicos.sh` + verificador.

## Decisiones y ambigüedades (4.ª pasada)
ninguna nueva

---

## (histórico) Reporte — REV-12 3.ª pasada

> **AVANCE: 5 / 5 — 100 %.** Veredicto de la revisión: **FAIL (0 Alta · 1 Media · 3 Baja)**, ver [INFORME.md](./INFORME.md).

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-rev12-notificaciones` (solo `docs/`)
- Peldaño: revisión con ejecución real (regresión, ci_pasos, prueba temporal con rol real) — no aplica a producto.

## Completado
| ID | Qué | Comando | Resultado |
|---|---|---|---|
| M1 | Doble vs productor campo a campo | `git show`/`git diff --stat 634e18ac0 28b13bad9` | PASS → evidencia/s1 |
| M2 | Regresión `--rerun-tasks` | `./gradlew {comun-mensajeria,notificaciones}:{...}` | 1 rojo (R12-18) → evidencia/s2, s3 |
| M3 | `ci_pasos.sh` | `COLA=3 bash ci_pasos.sh` | «FALLOS: ninguno» → evidencia/s5 |
| M4 | R12-15 con rol real | prueba temporal, borrada | 5/5 con contexto de sistema → evidencia/s4 |
| M5 | INFORME | — | escrito |

## A medias
ninguna

## Pendiente
ninguna (las correcciones son de EJEC-12)

## No cubierto
Ver INFORME §No cubierto.

## Desvíos del plan
- La primera regresión falló por `generateJooq` (sin base en 5433, ENVIRONMENT): se levantó PostgreSQL efímera como la CI.

## Riesgos residuales
R12-20 (traba por oyente si falta una DLT), mitigado por `crear-topicos.sh`.

## Decisiones y ambigüedades
ninguna nueva
