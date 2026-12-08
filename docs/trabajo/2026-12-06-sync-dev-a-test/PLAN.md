# Plan — Sincronización dev → test (marketplace Olas 1-3)

- Fecha: 2026-12-06 · Repos afectados: PasanakuBackend · Predecesor: ninguno
- Resultado observable: un PR a `test` que contiene todo `origin/dev` y conserva lo que existe solo en `origin/test` (Kong, arreglos del celular, CU-139 F1-bis).
- Kill-test: `git grep -n '^<<<<<<<\|^>>>>>>>'` con resultados, o un generador con diff tras regenerar.

## Alcance
- IN: merge `origin/dev` en rama `claude/sync-dev-a-test-20261206` (base `origin/test`), resolución de 99 conflictos, regeneración de generados, gates.
- OUT: refactor, cambios de guardas de CI, merge del PR.
- Ambigüedades registradas: ninguna al inicio (las decisiones de negocio se listan como DECISION_REQUIRED en el PR).

## H1 — Merge sin conflictos y con generadores en limpio
**CA:** Dado test y dev, cuando se mergea, entonces no quedan marcadores, los generadores no producen diff y los arreglos solo-de-test siguen presentes.
**DoD:** gates del encargo con salida en `evidencia/`.
**Estado:** A MEDIAS

### H1.S1 — Resolver fuentes
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Resolver conflictos de fuentes (docs, modelo, código, tests, ensayos, alertas) | unión de ambos lados, arreglos de test preservados | `git grep` de marcadores vacío | HECHO |
| H1.S1.M2 | Resolver `.gitleaksignore` por unión sin huellas nuevas | sin huellas nuevas | `git diff` revisado | HECHO |

### H1.S2 — Regenerar generados
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Regenerar DDL, semillas, catálogos, postman, gateway, compose, clientes | generadores sin diff | cada generador y `git status` limpio | HECHO |

### H1.S3 — Gates
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Gates Python (bóveda, seguridad, criterios, gateway) | OK | salidas | HECHO |
| H1.S3.M2 | BD en Docker + gradle build/check de servicios con conflicto | verde | salidas con conteos | HECHO |
| H1.S3.M3 | Frontend yarn install/lint/typecheck | lint y typecheck verdes en workspaces Node; workspaces Dart (`apps/movil`, `packages/diseno_flutter`): `dart format --set-exit-if-changed` exit 0, `dart analyze --fatal-infos` «No issues found!» exit 0, `verificar_frontend.py` «TODO OK» exit 0 (`evidencia/H1S3M3-dart-lint-analyze.txt`) | salidas | HECHO |
| H1.S3.M4 | Commit, push, PR a test | PR abierto sin merge | PR #684 (`claude/sync-dev-a-test-20261206` → `test`), luego mergeado por otros; dev y test NO están idénticos hoy (72/27 commits, 24 archivos de diferencia: `evidencia/H1S3M4-estado-dev-test.txt`), por eso no se descarta; la diferencia vigente es el flujo normal de gemelos | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Docker/gradle no disponibles en el entorno | gates BD sin ejecutar | declarar BLOQUEADO con evidencia |

## H2 — Segunda sincronización (R2): re-merge de `origin/dev` 7f067aba0 → e3f36df98
**CA:** Dado que R1 dio FAIL porque `origin/dev` avanzó (#639, #681, #682, #683, #636), cuando se hace `git merge origin/dev`, entonces dev y test son ancestros del head, sin marcadores, generadores sin diff y gates en verde.
**DoD:** `merge-base --is-ancestor` rc=0 (ambos); gates Python; BD aplicada; `build -x test`; `check` con todas las suites de los servicios tocados.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.M1 | `git merge origin/dev` (sin conflictos) | ambos ancestros | `--is-ancestor` rc=0 x2; `git grep` marcadores vacío | HECHO |
| H2.M2 | Regenerar generados y clientes | sin diff | `evidencia/regen-y-verificadores-r2.txt`, `openapi-clients-r2.txt` | HECHO |
| H2.M3 | Gates Python | OK | `evidencia/regen-y-verificadores-r2.txt` | HECHO |
| H2.M4 | BD + build + check (nucleo-financiero, identidad, cumplimiento, auditoria) | verde | `bd-aplicar-semillas-r2.txt`, `build-r2.txt`, `check-r2.txt`, `conteos-tests-r2.txt` | HECHO |
