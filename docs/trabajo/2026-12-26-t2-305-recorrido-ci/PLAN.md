# Plan — Condición 305: el recorrido del dinero corre en la CI

- Fecha: 2026-12-26 · Repos afectados: este · Predecesor: ninguno · Base: `dev` en `2dbb9fbc1`
- Resultado observable: el trabajo «Punta a punta financiero» de la CI ejecuta el recorrido del dinero de `nucleo-financiero`, y da rojo si alguno de sus dos módulos no ejecutó pruebas.
- Kill-test: borrar `RecorridoDelDineroE2ETest` y ver si el trabajo sigue verde.

## Hallazgos
- `.github/workflows/ci.yml`, trabajo `e2e-financiero`: corre `e2eTest` de los dos módulos. En `nucleo-financiero` no hay ninguna clase `*E2ETest`: Gradle dice `NO-SOURCE` y el trabajo sale verde.
- El corredor (`aportaya.base.gradle.kts`) usa `failOnNoDiscoveredTests = false` a propósito: `./gradlew e2eTest` global pasa por módulos sin pruebas. No se toca.
- `nucleo-financiero` no tiene webhook de recargas: le pregunta al proveedor y verifica la firma de su respuesta (`ClienteProveedorSimulado`). Esa es la vía verificada.
- Reversa: existe (CU-14), con pedido y firma de dos personas distintas.

## Alcance
- IN: un guardián en `scripts/ci` con su prueba, el trabajo de la CI, una prueba `*E2ETest` en `nucleo-financiero` y lo mínimo en los ayudantes de prueba.
- OUT: código de producto, el corredor de Gradle, los demás trabajos de la CI.
- Ambigüedades registradas: ninguna.

## H1 — El recorrido corre y el control no miente
**CA:** Dado el trabajo financiero de la CI, cuando un módulo exigido no ejecuta ninguna prueba, entonces el trabajo da rojo; y con las pruebas puestas recorre carga, transferencia y reversa.
**DoD:** guardián en verde y en rojo demostrado, `e2eTest` de los dos módulos en verde, barrido y formato en verde. **Estado:** HECHO

### H1.S1 — El guardián
**CA:** Cero pruebas, todas omitidas o sin reporte dan rojo. **DoD:** su `--self-test`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Guion que cuenta lo ejecutado por módulo | cada caso malo sale con código 1 | `python3 -I scripts/ci/e2e_ejecutadas.py --self-test` | HECHO |
| H1.S1.M2 | Conectarlo a la CI | el trabajo lo corre después de `e2eTest` | lectura del YAML con un analizador | HECHO |
| H1.S1.M3 | Rojo sin la clase nueva | código 1 contra Gradle real | `e2eTest` + guardián sin la clase | HECHO |

### H1.S2 — El recorrido
**CA:** Dadas dos personas sin saldo, cuando una carga, transfiere y se reversa, todo repetido, entonces cada operación se cuenta una vez en saldo, libro y Kafka. **DoD:** `:servicios:nucleo-financiero:e2eTest`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Token de acceso firmado y proveedor con otra firma en los ayudantes | el servicio acepta el token por HTTP | la prueba de M2 | HECHO |
| H1.S2.M2 | `RecorridoDelDineroE2ETest` | en verde con PostgreSQL y Kafka reales | `:servicios:nucleo-financiero:e2eTest` | HECHO |
| H1.S2.M3 | Mutaciones descartables | cada una pone la prueba en rojo y se revierte | `e2eTest` con la mutación | HECHO |
| H1.S2.M4 | Regresión de lo tocado | en verde | `spotlessCheck`, `testBarrido` y las pruebas que usan los ayudantes | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| `tarifas`, `grupos` e `identidad` no se levantan | esos tramos no se prueban de verdad | dobles declarados que ya usa el módulo |
| Otro agente compila a la vez | choques | `flock` por cada comando de Gradle |
