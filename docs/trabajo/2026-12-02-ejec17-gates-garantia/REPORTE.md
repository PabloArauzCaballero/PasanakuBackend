# Reporte — EJEC-17 · Gates `testBarrido` y `spotlessCheck` de garantía en verde

> **AVANCE: 6 / 6 — 100,0 %.** `testBarrido` (2/2) y `spotlessCheck` de garantía en VERDE; regresión del módulo igual que antes: test 41/41, webTest 49/49, integrationTest 104/104, 0 omitidos.

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec17-gates-garantia` (base `origin/claude/nice-mayer-29szbv` `70dc90d7c`)
- Peldaño de evidencia alcanzado: `REGRESSION_VERIFIED` para el alcance del lote (gates del módulo + regresión completa de garantía, salidas pegadas). No hay superficie de comportamiento nueva: el cambio es formato y reubicación de tests.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | PostgreSQL 16 local en 127.0.0.1:5433 con `00-arranque.sql` + `sql/aplicar.sql` (lo pide `generateJooq`) | `psql ... -f sql/aplicar.sql` | PASS exit 0 (`evidencia/H1-S1-M1-base-local.txt`) |
| H1.S1.M2 | Gates antes: `testBarrido` FAILED (`CU25RolRealTest.java 366 lineas (limite 300)`), `spotlessJavaCheck` FAILED (5 archivos) | `./gradlew :servicios:garantia:testBarrido :servicios:garantia:spotlessCheck --continue` | Rojo confirmado (`evidencia/antes-gates.txt`) |
| H1.S1.M3 | Regresión antes: test 41, webTest 49, integrationTest 104, 0 fallos | `./gradlew :servicios:garantia:test webTest integrationTest --continue` | BUILD SUCCESSFUL (`evidencia/antes-regresion.txt`) |
| H1.S2.M1 | `spotlessApply` en garantía: 5 archivos; en `src/main` solo un comentario partido en 2 líneas (`CU29DevolverFondo`) y una línea en blanco quitada (`FondoRepositorio`) | `./gradlew :servicios:garantia:spotlessCheck` | PASS BUILD SUCCESSFUL (`evidencia/H1-S2-M1-spotlessCheck.txt`) |
| H1.S2.M2 | `CU25RolRealTest` (415 líneas tras formato) partido: quedan resolución + concurrencia (3 tests, 203 líneas); el lado del imputado pasa a `CU25DescargoRolRealTest` (6 tests, 245 líneas). Bloque movido byte a byte idéntico; 9 `@Test` y 19 líneas con aserción antes y después | `diff` contra `HEAD` + `grep -c` | PASS IDENTICO (`evidencia/H1-S2-M2-conteo.txt`) |
| H1.S3.M1 | Gates + regresión después: todo en verde, mismos conteos; `CU25RolRealTest` 3/3 y `CU25DescargoRolRealTest` 6/6 en integrationTest | `./gradlew :servicios:garantia:test webTest integrationTest testBarrido spotlessCheck --continue` | PASS BUILD SUCCESSFUL (`evidencia/despues-regresion.txt`) |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Evidencia
```text
$ ./gradlew :servicios:garantia:testBarrido :servicios:garantia:spotlessCheck --continue   (ANTES)
BarridoTest > tamano-archivo: ningun archivo llega a 300 lineas FAILED
    Expecting empty but was: ["test/java/bo/aportaya/garantia/CU25RolRealTest.java  366 lineas (limite 300)"]
2 tests completed, 1 failed
> Task :servicios:garantia:testBarrido FAILED
> Task :servicios:garantia:spotlessJavaCheck FAILED
  Violations also present in: CUIngresoAlFondoTest.java, FondoRepositorioTest.java (+ CU29DevolverFondo, FondoRepositorio, CU25RolRealTest)
BUILD FAILED in 22s
EXIT=1

$ ./gradlew :servicios:garantia:test webTest integrationTest --continue   (ANTES)
BUILD SUCCESSFUL in 1m 16s
EXIT=0
test tests 41 failures 0 errors 0 skipped 0
webTest tests 49 failures 0 errors 0 skipped 0
integrationTest tests 104 failures 0 errors 0 skipped 0

$ ./gradlew :servicios:garantia:test webTest integrationTest testBarrido spotlessCheck --continue   (DESPUÉS)
> Task :servicios:garantia:test
> Task :servicios:garantia:webTest
> Task :servicios:garantia:integrationTest
> Task :servicios:garantia:testBarrido
> Task :servicios:garantia:spotlessJavaCheck
> Task :servicios:garantia:spotlessCheck
BUILD SUCCESSFUL in 1m 20s
EXIT=0
test tests 41 failures 0 errors 0 skipped 0
webTest tests 49 failures 0 errors 0 skipped 0
integrationTest tests 104 failures 0 errors 0 skipped 0
testBarrido tests 2 failures 0 errors 0 skipped 0
<testsuite name="bo.aportaya.garantia.CU25RolRealTest" tests="3" skipped="0" failures="0" errors="0"
<testsuite name="bo.aportaya.garantia.CU25DescargoRolRealTest" tests="6" skipped="0" failures="0" errors="0"
```
- `evidencia/antes-gates-sin-base.txt`: primera corrida sin base local (`generateJooq`: conexión rechazada a 5433).
- `evidencia/alcance-diff.txt`: `git diff --stat` contra la base, fuera de `docs/`: solo 6 archivos de `servicios/garantia`.

## No cubierto
- No se corrió `check` completo del módulo (cobertura JaCoCo, mutación, etc.): el lote pedía `testBarrido`, `spotlessCheck` y la regresión. El cambio no toca código de producción ejecutable, así que la cobertura no debería moverse, pero no se observó.
- No se corrieron los gates de otros servicios ni el `testBarrido` agregado del monorepo.

## Desvíos del plan
- Entorno de nube: `dockerd` arrancado a mano; `postgres:16` bajado de `mirror.gcr.io` y re-etiquetado; `TESTCONTAINERS_RYUK_DISABLED=true` (mismo procedimiento que EJEC-14). PostgreSQL 16 local del contenedor en 5433 para `generateJooq`.
- En la partición se perdió por error el Javadoc de una línea sobre `Imputacion`; lo detectó el `diff` de control y se restauró antes de la corrida final.

## Riesgos residuales
- **Conflicto con EJEC-7b (moneda)**: si esa rama edita `CU25RolRealTest.java` en las líneas 205–414, el cambio tiene que ir ahora a `CU25DescargoRolRealTest.java`. Los otros archivos solo cambian formato (google-java-format vía spotless); un `spotlessApply` tras el merge resuelve los choques de formato.
- `CU25DescargoRolRealTest` duplica dos ayudantes triviales de 3 líneas (`limpiar`, `corto`) de `CU25RolRealTest`, igual que ya hacen otros tests del módulo; no se movieron a `BaseDeGarantia` para no tocar un archivo que también usan otros tests.

## Archivos tocados en `servicios/garantia`
| Archivo | Cambio |
|---|---|
| `src/main/java/bo/aportaya/garantia/aplicacion/CU29DevolverFondo.java` | formato (comentario partido en 2 líneas) |
| `src/main/java/bo/aportaya/garantia/infraestructura/FondoRepositorio.java` | formato (línea en blanco quitada) |
| `src/test/java/bo/aportaya/garantia/CU25RolRealTest.java` | formato + se le quitan 6 tests (movidos) y el import no usado |
| `src/test/java/bo/aportaya/garantia/CU25DescargoRolRealTest.java` | **nuevo**: los 6 tests del lado del imputado, idénticos |
| `src/test/java/bo/aportaya/garantia/CUIngresoAlFondoTest.java` | formato |
| `src/test/java/bo/aportaya/garantia/FondoRepositorioTest.java` | formato |

## Decisiones y ambigüedades
- A1 (confirmar con Pablo / dueño de garantía): la partición se hizo por tema — `CU25RolRealTest` conserva resolución y concurrencia (EJ1-N1, REV1-R2-04); `CU25DescargoRolRealTest` lleva lo del imputado (EJ1-N2, REV1-R3-03, R-GAR-16).
- A2: se aceptó el reformateo de 2 archivos de `src/main` porque el gate lo exige; es solo formato.
- No hubo umbrales literales que mover: la única regla del barrido en rojo era el tamaño de archivo.
