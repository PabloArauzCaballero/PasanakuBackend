# Plan — Pruebas "sin PII" que fallan al azar por UUID

- Fecha: 2026-12-03 · Repos afectados: PasanakuBackend (solo tests) · Rama: `claude/mvp-flaky-pii` desde `origin/dev` `fc627d869`
- Resultado observable: el job de CI "Los cinco corredores" deja de ponerse en rojo al azar por aserciones
  `doesNotContain("<numero corto>")` que chocan con dígitos de un UUID / digest aleatorio; las pruebas siguen
  fallando si el dato sensible (importe / puntaje) aparece de verdad.
- Kill-test: con un UUID fijo que contiene "437" (o un digest con "512") la aserción nueva sigue en verde, y con el
  importe inyectado en la fila se pone en rojo.

## Clasificación (regla 80.4)
`TEST_BUG`: la aserción compara un número corto contra un texto que también trae identificadores aleatorios
(UUID v4 / SHA-256 hex). P(UUID con "437") ≈ 1 - (1-16^-3)^30 ≈ 0,7 % por UUID; la fila de bitácora trae 3 UUID
→ ≈2 %. El digest SHA-256 (64 hex) con "512" ≈ 1,5 %.

## Alcance
- IN (texto con UUID/digest aleatorio + número corto):
  - `servicios/aportes/.../CU14ReversaConReembolsoSolicitadoTest.java:149` `"437"` sobre `valor_nuevo` (JSON con obligacionId, pagoId, eventoId UUID).
  - `servicios/aportes/.../CU14ReversaNoAplicadaTest.java:53` `"400"` sobre el mismo `valor_nuevo` (mismo defecto, mismo servicio).
  - `servicios/grupos/.../CU137DesempateSorteadoTest.java:193` `"512"` sobre entropías `snapshot:<sha256 hex>`.
- OUT (analizados y se dejan, ver REPORTE):
  - transparencia `CU97RechazosTest:192 "37"`, `CU97Test:92 "42"`: el mensaje sale de `SenalDeRiesgo.mensajeEnHechos`, frase sin UUID.
  - transparencia `PerfilEnGrupoWebTest:113 "420"`: UUID fijos `e2000000-…`, determinista.
  - grupos `HechosCaidaTest:240 "591"`: URI exacta fija (`containsExactly("/usuarios/busquedas/por-telefono")`).
  - entregas `CU22MiCobroTest:154`: número enmascarado sin UUID.
  - `"1234567"` (entregas ×2, identidad ×3, transparencia ×1): 7 dígitos; P(colisión con un UUID) ≈ 26·16^-7 ≈ 1e-7, no es el flaky observado. Se registra como riesgo residual.
  - Código de producción: no se toca.
- Ambigüedades: ninguna de negocio. Supuesto: un UUID canónico o un digest hex de ≥32 caracteres no transporta un importe/puntaje; todo lo demás del texto sigue sometido a la aserción original.

## Diseño del arreglo
Neutralizar SOLO los identificadores aleatorios (regex UUID canónico y hex ≥32) reemplazándolos por `<id>` y
aplicar la aserción original (`doesNotContain("437")`, etc.) sobre el resto; se agrega además la forma completa
(`"437.00"`) sobre el texto crudo. La prueba conserva su fuerza sobre todo lo que no es un id aleatorio.
Se agrega a cada clase un test determinista de la causa (UUID/digest fijo con los dígitos → verde; importe
inyectado → rojo con `AssertionError`).

## H1 — Las tres pruebas dejan de fallar al azar sin debilitar el requisito
**CA:** Dado un texto con un id aleatorio que contiene los dígitos, cuando corre la aserción, entonces pasa; dado el importe/puntaje presente, entonces falla.
**DoD:** spotlessApply · `./gradlew :servicios:aportes:test :servicios:grupos:test --rerun-tasks` verde · cada clase tocada 10 veces seguidas verde · `testBarrido` verde.
**Estado:** HECHO

### H1.S1 — aportes
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Helper `sinIdsAleatorios` + aserción nueva en CU14ReversaConReembolsoSolicitadoTest y test de causa | UUID fijo con "437" no rompe; "437.00" inyectado sí | `./gradlew :servicios:aportes:test --tests '*CU14ReversaConReembolsoSolicitadoTest' --rerun-tasks (corredor real: `integrationTest`, `test` excluye `CU*Test`)` verde | HECHO (evidencia/aportes-dirigido.txt: 7/7) |
| H1.S1.M2 | Ídem en CU14ReversaNoAplicadaTest ("400") | ídem con "400" | `./gradlew :servicios:aportes:test --tests '*CU14ReversaNoAplicadaTest' --rerun-tasks` verde | HECHO (evidencia/aportes-dirigido.txt: 6/6) |

### H1.S2 — grupos
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Helper + aserción nueva en CU137DesempateSorteadoTest y test de causa | digest fijo con "512" no rompe; "512.75" inyectado sí | `./gradlew :servicios:grupos:test --tests '*CU137DesempateSorteadoTest' --rerun-tasks` verde | HECHO (evidencia/grupos-dirigido.txt: 8/8, corredor `integrationTest`) |

### H1.S3 — verificación
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Demostración: versión vieja falla con UUID fijo, nueva no | salida literal en evidencia | test de causa verde + `evidencia/causa.txt` | HECHO (tests de causa verdes + evidencia/causa.txt) |
| H1.S3.M2 | spotless + suites de aportes y grupos completas | exit 0 | `./gradlew spotlessApply` y `./gradlew :servicios:aportes:test :servicios:grupos:test --rerun-tasks` | HECHO (evidencia/suites-resumen.txt: 877 tests, 0 fallos) |
| H1.S3.M3 | 10 corridas seguidas por clase tocada | 30/30 verde | bucle en `evidencia/diez-corridas.txt` | HECHO (evidencia/diez-corridas.txt: 10/10 por clase) |
| H1.S3.M4 | testBarrido | exit 0 | `./gradlew testBarrido` | HECHO (evidencia/testBarrido.txt exit=0; primer intento rojo por 325 líneas en CU137, corregido) |
| H1.S3.M5 | REPORTE.md + PR a dev | PR abierto | `gh api` POST pulls | HECHO (PR #582 abierto, REPORTE.md escrito) |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Suites con Testcontainers lentas/no disponibles | No se puede verificar | Verificar docker antes; si falla, BLOQUEADO con evidencia |

## Desvíos registrados
- Las clases `CU*Test` están excluidas de `test` y corren en `integrationTest` (`buildSrc/src/main/kotlin/aportaya.base.gradle.kts:122-123`). Los DoD usan `integrationTest`; `test` se corre igual porque lo pide el encargo.
- El helper de aportes va en `BaseDeReversaDeAporte` (clase base común de ambos CU14) en vez de duplicarse.
- `testBarrido` (regla de 300 líneas) puso en rojo CU137DesempateSorteadoTest (325 líneas). El helper pasó a
  `servicios/grupos/src/test/java/bo/aportaya/grupos/IdsAleatorios.java` y el test de causa a `IdsAleatoriosTest`
  (unitario, corredor `test`). Se re-corrieron suite de grupos y las 10 corridas (la evidencia previa venció).
