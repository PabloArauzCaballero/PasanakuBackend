# Plan — `FalloDeLaConsultaDelReporteTest` en rojo por timeout en el CI de #960

- Fecha: 2026-12-16 · Repos afectados: PasanakuBackend · Rama: `codex/backoffice-seguridad-rotacion-20261215` (PR #960, pedido explícito de Pablo) · Predecesor: ninguno
- Resultado observable: el job «Los cinco corredores» de #960 deja de fallar en `servicios:auditoria:test` por `armar() timed out after 5 seconds`.
- Kill-test: `./gradlew :servicios:auditoria:test --tests '*FalloDeLaConsultaDelReporteTest'` con el `armar()` del primer test todavía tardando segundos.

## Hallazgos (fase 1)
- Hecho: el CI de #960 falla dos veces con `java.util.concurrent.TimeoutException: armar() timed out after 5 seconds` (job 152212540501).
- Hecho: el límite de 5 s por método viene de `buildSrc/src/main/kotlin/aportaya.base.gradle.kts:148` y es política del repo («no se suben los timeouts»).
- Hecho: en local (4 CPU, un solo build) el test pasa, pero el primer método tarda 2,344 s y el segundo 0,011 s → costo único de arranque en frío dentro de `armar()`.
- Hecho: `CU58EjecutarReporte` solo pasa el `DSLContext` a colaboradores que el test ya reemplaza por dobles (`CU58EjecutarReporte.java:96`, `:215`, `:238`); nunca le llama métodos.
- Hipótesis: el costo lo pone `mock(DSLContext.class)` (interfaz de jOOQ con cientos de métodos, instrumentada por el mock maker inline). Se mata midiendo `armar()` con y sin ese mock.

## Alcance
- IN: `servicios/auditoria/src/test/java/bo/aportaya/auditoria/aplicacion/FalloDeLaConsultaDelReporteTest.java`.
- OUT: el límite de 5 s, la configuración de Gradle, el código de producción de CU-58, el otro rojo de `dev` (`MatrizDeAutorizacionContratoTest`), el resto de #960.
- Ambigüedades: ninguna.

## H1 — El test de CU-58 entra en el presupuesto de 5 s sin subir el límite
**CA:** Dado el corredor `test` con 5 s por método, cuando corre `FalloDeLaConsultaDelReporteTest`, entonces sus dos métodos pasan y ningún `armar()` paga segundos de arranque.
**DoD:** test dirigido en verde con tiempos por método · `spotlessCheck` del módulo · `:servicios:auditoria:test` completo en verde · CI de #960 en el job «Los cinco corredores».
**Estado:** HECHO (para este test; el job sigue rojo por `contractTest`, ajeno — ver REPORTE)

### H1.S1 — Diagnóstico y corrección
**CA:** la causa del tiempo queda demostrada y el doble caro se reemplaza sin debilitar aserciones.
**DoD:** salidas en `evidencia/`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Medir el costo de `mock(DSLContext.class)` vs. un `DSLContext` real sin conexión | Queda medido cuál de los dos pone los segundos | Test de medición temporal fuera del repo → tiempos | HECHO — `evidencia/M1-medicion.txt` |
| H1.S1.M2 | Reemplazar `mock(DSLContext.class)` por `DSL.using(SQLDialect.POSTGRES)` en `armar()` | Las dos aserciones quedan intactas y el primer método baja de 2,3 s | `./gradlew :servicios:auditoria:test --tests '*FalloDeLaConsultaDelReporteTest'` → 2 PASS + tiempos del XML | HECHO — `evidencia/M2-test-dirigido.txt` (2,344 s → 1,015 s) |
| H1.S1.M3 | Formato y regresión del módulo | Spotless y todo `:servicios:auditoria:test` en verde | `./gradlew :servicios:auditoria:spotlessCheck :servicios:auditoria:test` → exit 0 | HECHO — `evidencia/M3-regresion-modulo.txt` |
| H1.S1.M4 | CI de #960 | El job «Los cinco corredores» ya no falla por este test | `gh api …/commits/<sha>/check-runs` → conclusión del job | HECHO — `evidencia/M4-ci.txt` (paso «13 · test» en verde; el job sigue rojo por `contractTest`, ajeno) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El costo está en otro mock (`Datos`, `Outbox`) y no en `DSLContext` | El cambio no alcanza | M1 lo mide antes de editar |
| El corredor tiene otro rojo, ajeno a este test | El job sigue rojo | Se reporta aparte, sin arreglarlo (fuera de alcance) |
