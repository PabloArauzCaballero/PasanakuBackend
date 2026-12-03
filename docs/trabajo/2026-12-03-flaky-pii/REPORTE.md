# Reporte — Pruebas "sin PII" que fallan al azar por UUID

> **AVANCE: 8 / 8 — 100 %.**

- Fecha: 2026-12-03 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-flaky-pii` (desde `origin/dev` `fc627d869`) · PR: #582 → `dev` (sin mergear)
- Peldaño de evidencia alcanzado: `REGRESSION_VERIFIED` local para los módulos tocados (aportes, grupos). El CI del PR todavía no corrió al escribir esto.
- Clasificación del fallo: `TEST_BUG` (regla 80.4). No se tocó código de producción.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `filaSinPii` (aportes) ya no falla por un UUID con "437"; sigue fallando si el importe aparece en la fila | `./gradlew :servicios:aportes:integrationTest --tests '*CU14ReversaConReembolsoSolicitadoTest' --rerun-tasks` | PASS 7/7 · `evidencia/aportes-dirigido.txt` |
| H1.S1.M2 | `sinPagoDejaFila` (aportes) ídem con "400" | `… --tests '*CU14ReversaNoAplicadaTest'` | PASS 6/6 · `evidencia/aportes-dirigido.txt` |
| H1.S2.M1 | `elPaqueteDeCu61LoVerifica` (grupos) ya no falla por un digest con "512" | `./gradlew :servicios:grupos:test --tests '*IdsAleatoriosTest' :servicios:grupos:integrationTest --tests '*CU137DesempateSorteadoTest' --rerun-tasks` | PASS 4/4 + 7/7 · `evidencia/grupos-dirigido.txt` |
| H1.S3.M1 | Causa demostrada: con id fijo la aserción vieja falla y la nueva no; con el dato inyectado la nueva falla | tests de causa + simulación N=200 000 | PASS · `evidencia/causa.txt` |
| H1.S3.M2 | spotless sin cambios pendientes; suites completas en verde | `./gradlew spotlessApply` · `./gradlew :servicios:aportes:test :servicios:grupos:test --rerun-tasks` · `… integrationTest` | PASS · `evidencia/spotless.txt`, `suites-*.txt`, `suites-resumen.txt` |
| H1.S3.M3 | 10 corridas seguidas por clase tocada en verde | bucle en `evidencia/diez-corridas.txt` | PASS 10/10 aportes (CU14 ×2) y 10/10 grupos tras el último cambio |
| H1.S3.M4 | Reglas de barrido del monorepo | `./gradlew testBarrido --rerun-tasks --continue` | PASS exit 0 · `evidencia/testBarrido.txt` (1.er intento rojo: `evidencia/testBarrido-1-rojo-300-lineas.txt`) |
| H1.S3.M5 | PR abierto a dev y este reporte | `gh api repos/…/pulls` | PR #582 |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| — | ninguno | El merge del PR #582 es decisión del dueño del repo (no se mergea desde acá). |

## Evidencia
```text
$ cat evidencia/causa.txt
Simulacion (python, mismo regex que los tests) N=200000 por caso
aportes fila 3 UUID / '437': aserción vieja falla 5220/200000 = 2.61 %  · aserción nueva falla 0/200000
aportes fila 3 UUID / '400': aserción vieja falla 5187/200000 = 2.59 %  · aserción nueva falla 0/200000
grupos snapshot:sha256 / '512': aserción vieja falla 3006/200000 = 1.50 %  · aserción nueva falla 0/200000

$ cat evidencia/suites-resumen.txt
aportes:test: tests=97 failures=0 errors=0 skipped=0
aportes:integrationTest: tests=272 failures=0 errors=0 skipped=0
grupos:test: tests=141 failures=0 errors=0 skipped=0
grupos:integrationTest: tests=367 failures=0 errors=0 skipped=0
grupos:test (tras mover helper a IdsAleatorios): tests=145 failures=0 errors=0 skipped=0
grupos:integrationTest (tras mover helper a IdsAleatorios): tests=366 failures=0 errors=0 skipped=0

$ ./gradlew testBarrido --rerun-tasks --continue
BUILD SUCCESSFUL in 1m 3s
testBarrido exit=0
```
Las 10 corridas (extracto, ver `evidencia/diez-corridas.txt`):
```text
corrida 10 exit=0 | aportes.CU14ReversaConReembolsoSolicitadoTest tests="7" failures="0" errors="0" | aportes.CU14ReversaNoAplicadaTest tests="6" failures="0" errors="0" | grupos.CU137DesempateSorteadoTest tests="8" …
grupos corrida 10 exit=0 | grupos.IdsAleatoriosTest tests="4" failures="0" errors="0" | grupos.CU137DesempateSorteadoTest tests="7" failures="0" errors="0"
```

### Cómo quedó la aserción
Solo se reemplazan por `<id>` los identificadores aleatorios (UUID canónico o hex ≥ 32, delimitados por `\b`); sobre
todo lo demás se aplica la misma aserción de antes, con los mismos dígitos. Por eso sigue fallando si el dato
aparece como `437`, `437.00`, `"437.00"`, `43700` o `Bs 437.00` (probado en los tests de causa). El UUID de la persona
se sigue buscando en el texto crudo.

## No cubierto
- No se corrió el CI real del PR (se esperan sus checks en #582). La verificación es local, con Postgres 16 en 5433 + Testcontainers.
- Las 10 corridas no prueban la ausencia de flaky por sí solas (con 2,6 % de probabilidad, 10 verdes también eran
  probables antes); la prueba es la simulación de 200 000 casos y los tests de causa deterministas.
- Un importe pegado sin separador a un digest hex (p. ej. `…9512.75`) se neutralizaría junto con el digest. Ningún formato actual lo produce.

## Desvíos del plan
- Las clases `CU*Test` corren en `integrationTest` (`buildSrc/src/main/kotlin/aportaya.base.gradle.kts:122-123`), no en `test`. El primer `:servicios:aportes:test` en verde no las había ejercitado; se corrió `integrationTest`. El comando del encargo (`… :test`) se corrió igual.
- `testBarrido` falló porque `CU137DesempateSorteadoTest` llegó a 325 líneas (el límite es 300). El helper pasó a `grupos/IdsAleatorios.java` y el test de causa a `grupos/IdsAleatoriosTest.java`. Después se re-corrieron la suite de grupos y las 10 corridas.
- Entorno: Docker Hub devolvió 429. Se trajo `postgres:16`, `apache/kafka:3.8.1` y `testcontainers/ryuk:0.12.0` de `mirror.gcr.io` y se re-etiquetaron con el mismo nombre. Fue solo local, sin cambios en el repo.
- Se aplicó `CU14ReversaNoAplicadaTest:53` ("400") aunque no estaba entre los dos confirmados: tiene el mismo defecto, en el mismo módulo y sobre la misma fila.

## Riesgos residuales
- `doesNotContain("1234567")` en entregas (×2), identidad (×3) y transparencia (×1): ahí puede haber UUID, pero con 7 dígitos la probabilidad de colisión es ≈1e-7 por UUID. Quedan sin tocar.
- Se analizaron y se dejaron porque su texto no tiene ids aleatorios: transparencia `CU97RechazosTest:192` ("37") y `CU97Test:92` ("42") (frase de `SenalDeRiesgo.mensajeEnHechos`), `PerfilEnGrupoWebTest:113` ("420", UUID constantes), grupos `HechosCaidaTest:240` ("591", URI fija) y entregas `CU22MiCobroTest:154` (número enmascarado).

## Decisiones y ambigüedades
- Supuesto: un UUID canónico o un digest hex de 32 caracteres o más no transporta un importe ni un puntaje. Confirmar con quien sea dueño de las pruebas de PII de aportes y grupos.
- El helper está duplicado entre aportes (`BaseDeReversaDeAporte`) y grupos (`IdsAleatorios`): no hay un módulo de utilidades de test común a los servicios, y crear uno quedaba fuera de alcance.
