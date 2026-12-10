# Plan — dec7-movil: filas abiertas restantes de móvil, recarga, campaña y recorridos

- Fecha: 2026-12-10 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-10-dec6-movil`
- Rama: `claude/dec7-movil-20261210` (desde `origin/pablo/tren2-20261210`).
- Resultado observable: las filas abiertas de `2026-09-28-testflight-ios`, `2026-12-09-face-id-ios`, `2026-10-24-recarga-simulada-hexagonal`, `2026-10-03-campania-cu-principales`, `2026-12-09-dec2-recorridos` y `2026-12-10-dec6-movil` quedan en el estado que su evidencia respalda; solo permanecen abiertas las que exigen el iPhone de Pablo, un parámetro sin fuente (97.5.4) o una acción sobre TEST.
- Kill-test: una fila marcada `HECHO` sin salida literal pegada.

## Alcance
- IN: regresión completa `./gradlew verificar` (H8.S1.M1 de recarga); guiones de campaña al contrato vigente y re-corrida local (H5.S6.M1, H6.S8.M1, H1.S3.M1); clasificación de H2.S4.M1; clasificación honesta de las filas que no se pueden cerrar.
- OUT (quedan como están): TestFlight H1.S3.M1/H1.S6.M3/H1.S8.M4 y Face ID H1.S1.M4 (iPhone de Pablo); recarga H4.S3.M3 (parámetro sin fuente, 97.5.4); H7.S2.M3 (`patrol test` exige emulador/dispositivo) y H7.S2.M4 (recorrido en TEST).
- Ambigüedades registradas: ninguna nueva.

## H1 — Regresión y campaña
**CA:** Dado el estado de `dev` + dec5/dec6, cuando se corre la regresión completa y la campaña local, entonces hay salida literal y las filas tienen el estado que esa salida respalda.
**DoD:** `./gradlew verificar` con su código de salida; `campania_todo.py` sin 5xx; `plan_status.py`.
**Estado:** A MEDIAS

### H1.S1 — regresión completa
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Correr `./gradlew verificar` de todo el monorepo | termina con BUILD SUCCESSFUL | `evidencia/H8S1M1-verificar-completo.txt` | A MEDIAS — corre `./gradlew verificar` en segundo plano; qué anda: arranca y genera OpenAPI; qué no anda: sin resultado final todavía; falta: leer BUILD SUCCESSFUL/FAILED y pegarlo; quedó en la rama, solo documentación |

### H1.S2 — campaña local
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Levantar el stack local (ensayo dec3) y actualizar los guiones al contrato vigente | `campania_todo.py` sin 5xx y 4xx clasificados | `evidencia/H1S2M1-campania.txt` | A MEDIAS — no se empezó: exige levantar el stack local (Gradle ocupado, un build a la vez); falta actualizar guiones h2_*/h3_* a D25/D28 y correr; sin cambios de código |

### H1.S3 — documentación de estados
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Reflejar en los seis planes el estado real | `plan_status.py` coherente con la evidencia | `python3 .claude/hooks/plan_status.py` | A MEDIAS — pendiente de los dos resultados anteriores |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin Flutter SDK, emulador ni iPhone | filas de app no se cierran | quedan abiertas, declaradas |
| Memoria / tiempo del stack local | corridas parciales | un build a la vez; declarar lo no corrido |
