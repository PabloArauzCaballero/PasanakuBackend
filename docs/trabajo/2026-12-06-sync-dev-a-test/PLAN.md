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
| H1.S3.M3 | Frontend yarn install/lint/typecheck | lint y typecheck verdes en workspaces Node; los dos workspaces Dart sin ejecutar (sin `dart` en el entorno) | salidas | A MEDIAS |
| H1.S3.M4 | Commit, push, PR a test | PR abierto sin merge | URL del PR | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Docker/gradle no disponibles en el entorno | gates BD sin ejecutar | declarar BLOQUEADO con evidencia |
