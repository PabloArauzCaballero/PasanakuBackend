# Reporte — REV-18 · revisión independiente de EJEC-18 (dos pasadas)

> **AVANCE: 14 / 14 — 100 %.** Veredicto sobre la rama revisada @ `a8853ec4b`: **PASS — 0 Alta · 0 Media · 4 Baja** ([INFORME.md](./INFORME.md)). Primera pasada @ `5c6bf52c4`: FAIL (1 Media, R18-01, ahora cerrado).

- Fecha: 2026-12-03 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-rev18-pasarela` · Revisado sin modificar.
- Peldaño: `REGRESSION_VERIFIED` para lo ejercitado; lo no cubierto está en el INFORME.

## Completado (segunda pasada)
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H2.S1.M1 | Alcance del diff: solo backoffice + docs; backend idéntico | `git diff --stat 5c6bf52c4 a8853ec4b -- servicios contratos sql` | vacío |
| H2.S1.M2 | Backend fuera de TEST: 404 y arranque rechazado | `gradlew :servicios:aportes:check webTest testBarrido integrationTest --rerun-tasks` | PASS — `evidencia/P2-regresion-aportes.full.txt` |
| H2.S1.M3 | Specs del front + ataques propios | `yarn test:front`; `playwright test e2e/rev18b-ataques-sonda.e2e.ts --retries=0` | PASS 1474/1474; ataques 2/2 (documentan R18-06/R18-07) |
| H2.S1.M4 | Visual 3 viewports × 2 temas, capturas miradas | `playwright test e2e/visual-pagos-simulados.e2e.ts --retries=0` | PASS 30/30 — `evidencia/P2-visual-e2e.txt` |
| H2.S1.M5 | Sonda contra el proceso real de aportes (perfil test) | `integrationTest --tests '*CU100Rev18SondaRealTest'` | PASS 3/3 — `evidencia/P2-sonda-real.txt` |
| H2.S1.M6 | `yarn lint`, `yarn test:front` | `yarn lint --force`; `yarn test:front --force --concurrency=1` | EXIT=0 (10/10, 14/14) |
| H2.S1.M7 | Regresión aportes y `ci_pasos.sh` | ver M2; `bash …/ci_pasos.sh` | EXIT=0; 15/15 «FALLOS: ninguno» |
| H2.S1.M8 | INFORME con veredicto arriba | `head -1 INFORME.md` | `VEREDICTO: PASS — 0 Alta · 0 Media · 4 Baja` |
| H1.S1.M1–M6 | Primera pasada | ver INFORME (sección primera pasada) | PASS |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Corrección de R18-02, R18-05, R18-06, R18-07 | fuera del alcance de la revisión (rama de ejecución) | quien ejecute EJEC-18 / CU-100 |

## Evidencia
Índice en INFORME.md; archivos `evidencia/P2-*` (segunda pasada) y `evidencia/M*-*`, `R18-*` (primera).

## No cubierto
Ver INFORME §«No cubierto» (stack completo con gateway, cuadre del mayor, proceso de producción desplegado, POST desviado de R18-06).

## Desvíos del plan
H2.S1.M5 se hizo contra el proceso real de aportes sin gateway ni nucleo-financiero (no contra el stack completo de TEST); declarado.

## Riesgos residuales
R18-06 hasta que se valide/codifique `grupo`: una URL fabricada muestra en producción una pantalla de prueba rota.

## Decisiones y ambigüedades
R18-06 como Baja; «solo TEST» = perfil `local`. Ambas a confirmar con Pablo.
