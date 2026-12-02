# Plan — REV10 · revisión ultra estricta de `claude/mvp-ejec10-entregas-stepup` (66a6bcc7)

- Fecha: 2026-12-02 · Repos: PasanakuBackend (solo docs) · Predecesor: EJEC10 (`docs/trabajo/2026-12-01-ejec10-entregas-stepup/`)
- Resultado observable: la orquestadora recibe `INFORME.md` con veredicto PASS/FAIL/BLOCKED por ítem (1–9 + B-48),
  hallazgos `R10-NN` con severidad, archivo:línea, reproducción y corrección.
- Kill-test: un ítem sin salida literal reproducida por esta sesión.

## Alcance
- IN: lectura del diff `origin/dev...66a6bcc7`, reproducción de tests (rol real, `--rerun-tasks`), `ci_pasos.sh` de ejec7,
  greps de logs de la corrida, ataques con tokens manipulados vía tests existentes o pruebas ad hoc en scratchpad.
- OUT: corregir código de producto. Solo se escribe en `docs/trabajo/2026-12-01-rev10-entregas/`.
- Ambigüedades: ninguna al abrir.

## H1 — Informe de revisión
**CA:** Dado el head 66a6bcc7, cuando la orquestadora lee el INFORME, entonces cada ítem tiene veredicto con salida literal.
**DoD:** INFORME.md + REPORTE.md en disco, push a `claude/mvp-rev10-entregas`, mensaje a la orquestadora.
**Estado:** HECHO

### H1.S1 — Reproducción
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Regresión entregas `--rerun-tasks` | 0 fallos | `./gradlew :servicios:entregas:check webTest integrationTest testBarrido --rerun-tasks` | HECHO |
| H1.S1.M2 | Regresión núcleo `--rerun-tasks` | 0 fallos | ídem nucleo-financiero | HECHO |
| H1.S1.M3 | `ci_pasos.sh` de ejec7 | «FALLOS: ninguno» | `bash ci_pasos.sh` | HECHO |
| H1.S1.M4 | grep B-33 sobre logs de la corrida | 0 datos financieros | `grep` sobre reportes XML | HECHO |

### H1.S2 — Revisión de código por ítem (1–7, 9, B-48)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Separación de funciones (ítem 1) | veredicto con archivo:línea | lectura + prueba | HECHO |
| H1.S2.M2 | Step-up (ítem 2) | ídem | ídem | HECHO |
| H1.S2.M3 | mi-cobro + política RLS (ítem 3) | ídem | ídem | HECHO |
| H1.S2.M4 | retiros por id (ítem 4) | ídem | ídem | HECHO |
| H1.S2.M5 | refondeo (ítem 6) | ídem | ídem | HECHO |
| H1.S2.M6 | compatibilidad de contratos (ítem 7) | ídem | `git diff` de los yaml | HECHO |
| H1.S2.M7 | palabras del reporte (ítem 9) y B-48 | ídem | lectura | HECHO |

### H1.S3 — Entrega
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | INFORME + REPORTE | existen con avance primero | `python3 .claude/hooks/report_gate.py --self-test` | HECHO |
| H1.S3.M2 | push + aviso | rama remota existe | `git ls-remote` | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| dockerd del contenedor cae | sin integrationTest | levantado a mano, se baja al cerrar |

## H2 — 2.ª pasada sobre `ced6d9ea` (pedido de la orquestadora, 2026-12-02)
**CA:** Dado el head ced6d9ea, cuando la orquestadora lee la sección «2.ª pasada» del INFORME, entonces cada cierre declarado tiene veredicto con salida literal y los ataques a R10-01 están ejecutados.
**DoD:** regresión ×2 `--rerun-tasks`, `ci_pasos.sh`, ataques propios con rol real, INFORME actualizado, push, aviso.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Regresión entregas en ced6d9ea | 0 fallos | `./gradlew :servicios:entregas:check webTest integrationTest testBarrido --rerun-tasks` | HECHO |
| H2.S1.M2 | Regresión núcleo en ced6d9ea | 0 fallos | ídem nucleo-financiero | HECHO |
| H2.S1.M3 | `ci_pasos.sh` en ced6d9ea | «FALLOS: ninguno» | `bash ci_pasos.sh` | HECHO |
| H2.S2.M1 | Ataques a R10-01/R10-02 (tercero, enfriamiento, autoverificación, heredada, cómplice, INSERT directo) | veredicto por ataque | `integrationTest --tests '*CURev10bAtaquesTest*'` | HECHO |
| H2.S2.M2 | Cierres R10-03…R10-11 y consumidores (backoffice, app, web) | veredicto por hallazgo | lectura + regresión | HECHO |
| H2.S3.M1 | INFORME/REPORTE actualizados, push y aviso | rama remota actualizada | `git ls-remote` | HECHO |

## H3 — 3.ª pasada sobre `2d8b04b9` (pedido de la orquestadora, 2026-12-02)
**CA:** Dado 2d8b04b9, cuando la orquestadora lee «3.ª pasada», entonces la corrección R10-14 está probada sobre una base con historia y el resto de lo pedido tiene veredicto con salida literal.
**DoD:** base con historia + aplicar ×2, arranque con config inválida, regresión ×2, `ci_pasos.sh`, INFORME, push, aviso.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Corrección R10-14 en base con historia ×2 | 2.ª corrida 0 | `psql -f sql/aplicar.sql` ×2 | HECHO |
| H3.S1.M2 | Arranque con config inválida/vacía | no arranca | `ArranqueTest` con env | HECHO |
| H3.S1.M3 | GET estado-de-las-firmas | sin PII; 401/403 | contrato + webTest | HECHO |
| H3.S1.M4 | DDL sobre aportes | veredicto | `git diff -- sql/` | HECHO |
| H3.S1.M5 | Regresión + ci | 0 fallos | gradle ×2 + ci_pasos | HECHO |
| H3.S2.M1 | INFORME/REPORTE, push, aviso | rama actualizada | `git ls-remote` | HECHO |

## H3.S3 — Adenda sobre `fb433aa1`
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S3.M1 | Control de actor operador + pruebas sin debilitar | rojo→verde; aserciones ≥ | `integrationTest --tests '*CU22ActorOperadorTest*'` con y sin control; regresión; ci | HECHO |

## H4 — 4.ª pasada sobre `93fccb49`
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Carreras, anulación con evidencia real, aserciones H10, R10-20, 91.6, regresión ×2, ci | veredicto con salida literal | `integrationTest --tests '*CURev10[cd]*'` + gradle ×2 + ci_pasos | HECHO |

## H5 — 5.ª pasada sobre `5d022fee` (detenida por pedido del usuario)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Identidad real, ataques a la anulación, regresión, ci | veredicto con salida literal | ver INFORME §5.ª pasada | A MEDIAS (falta comparar aserciones de las pruebas cambiadas y el ejemplo retirado de `aportes`) |
