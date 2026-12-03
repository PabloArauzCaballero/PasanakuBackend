PRE-PR: 5 fallos, 0 conflictos con dev, 0 con test

> **AVANCE: 10 / 10 — 100 %.** (microtareas de diagnóstico). Quedan **3 fallos ABIERTOS** que rompen la CI de los PR a `dev` y a `test`; 2 los corregí en esta rama (formato y longitud de archivo).

- Fecha: 2026-12-02/03 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-pre-pr` (desde `origin/claude/nice-mayer-29szbv`, con `fb87494a8` mergeado)
- Base analizada: nice-mayer `8a1a6ba4f` (el único commit posterior, `fb87494a8`, es solo docs: 1 línea en un REPORTE)
- Peldaño de evidencia: `TESTED` para las correcciones mecánicas (runners en verde, conteos idénticos a la línea base); el diagnóstico es observación directa de los gates.

## Lo que hay que arreglar antes del PR (en orden)

| # | Clase | Gate que rompe | Causa | Archivo | Arreglo sugerido |
|---|---|---|---|---|---|
| 1 | TEST_BUG | `./gradlew test/webTest/integrationTest/contractTest/sagaTest/jacoco…` (todos, en transparencia) y `check` | `CU71SnapshotTitularRolRealTest` llama a `snapshots.disponiblesDelTitular(dsl, foto, titular)` con `UUID`; la firma pasó a `ContextoSesion` (ver `CU75EmitirCertificado.java:103`) | `servicios/transparencia/src/test/java/bo/aportaya/transparencia/CU71SnapshotTitularRolRealTest.java:59` | pasar el `ContextoSesion` del participante, como hace CU75. Mientras no compila, **ninguna prueba ni piso de cobertura de transparencia corre** |
| 2 | PRODUCT_BUG (autorización) | `contractTest` · `MatrizDeAutorizacionContratoTest > toda operacion de participante que nombra a una persona declara como no cruza a otra` | `GET /aportes/participantes/{participanteId}/obligaciones-abiertas` (`listarMisObligacionesAbiertas`) exige `BILLETERA_VER` y nombra a una persona **sin ámbito declarado** (regla 90.1.2-3) | `servicios/aportes/src/main/java/bo/aportaya/aportes/web/RutasDeObligacionesDelParticipante.java:55` | declarar el ámbito de propiedad como las operaciones vecinas del mismo controlador |
| 3 | TEST_BUG | job `base` (paso 7) de ci.yml y job `esquema` de boveda-y-esquema.yml | `prueba_humo.sql` espera 55 tablas append-only selladas; hay **57**: `7d240746e` (R9-01/03/04) selló `transparencia.componente_score` y `transparencia.snapshot_reputacion` sin subir la cifra | `sql/50_verificacion/prueba_humo.sql:165-167` | subir 55 → 57 y agregar la línea al historial del comentario (decisión de quien selló: confirmar que ambos sellos son intencionales) |
| 4 | (formato) — **CORREGIDO** | `spotlessCheck` (job `codigo` paso 2) | 19 archivos sin formato en cumplimiento, notificaciones, tarifas, transparencia | ver commit `8a65f4579` | — |
| 5 | (longitud) — **CORREGIDO** | `testBarrido` · `tamano-archivo` (≥300 líneas) | 6 archivos Java: CU83DespacharLote 346, CU83VenenoRolRealTest 391, CU03ConcurrenciaRolRealTest 467, CU14ReversarTransaccion 313, CU14ContraAsientoTest 595, CU33Test 310 | ver commit `5109a2b59` | — |

La CI remota de nice-mayer (`fb87494a8`) confirma 1, 3 y 4: «Formato, reglas propias y compilación» = failure, «Base efímera, semillas y permisos» = failure, «Esquema, semillas y prueba de humo» = failure.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Merge simulado contra dev y test | `git merge-tree --write-tree --name-only` | PASS, 0 conflictos con ambos → `evidencia/merge_tree.txt` |
| H1.S2.M1 | `yarn lint` (incluye ≤200 líneas del frontend) | `yarn lint` | exit 0, 10/10 tareas → `evidencia/yarn_lint.txt` |
| H1.S2.M2 | `yarn typecheck` + `yarn test:front` en serie | `yarn test:front --concurrency=1` | exit 0, 14/14 (movil 964, backoffice 204 archivos, ui 40, diseño 152…) → `evidencia/yarn_test_front.txt` |
| H1.S2.M3 | job `boveda` + Postman/catálogo de `contratos` (ci_pasos.sh, verificar_criterios, etc.) | `bash evidencia/ci_pasos.sh` | 15/15 exit 0, «FALLOS: ninguno» → `evidencia/ci_pasos.txt` |
| H1.S2.M4 | job `codigo` | spotlessCheck, check, testBarrido, compileJava, erroresCatalogo | diagnosticados fallos 1, 4, 5 → `evidencia/gradle_codigo_2.txt`, `gradle_barrido_detalle.txt` |
| H1.S2.M5 | job `pruebas` (regresión Gradle completa, todos los servicios) | test, webTest, integrationTest, contractTest, sagaTest, jacocoTestCoverageVerification | test 1024/0 fallos, webTest 1250/0, integrationTest 2758/0, contractTest 68/**1**, sagaTest 8/0; transparencia no compila → `evidencia/gradle_pruebas_regresion.txt` |
| H1.S2.M6 | esquema ×2 + job `base` | `psql -f aplicar.sql` ×2, humo, semillas ×2, rechazo en producción, permisos | aplicar 1ª y 2ª exit 0; semillas ×2 exit 0; rechazo OK; **humo: FALLA R-AUD-01 57 de 55** → `evidencia/base_esquema.txt`, `prueba_humo.txt`, `tablas_selladas.txt` |
| H1.S2.M7 | Gates Flutter 3.44.8 (+ Angular f4/f5/f6) | dart format, analyze --fatal-infos, test:a11y, goldens ×2, builds, e2e | todos exit 0; goldens movil 274, diseño 20; e2e web 36 passed, backoffice 398 passed → `evidencia/flutter_gates.txt`, `angular_build_e2e.txt` |
| H1.S3.M1 | Correcciones mecánicas (spotless + partición) | 4 módulos: spotlessCheck check testBarrido test webTest integrationTest jacoco | BUILD SUCCESSFUL; conteos idénticos a la línea base → `evidencia/particion_*.txt` |
| H1.S4.M1 | Este reporte | — | en disco |

Extra: `e2e-financiero` (corre en el push a dev) exit 0 con 1 test; `:cyclonedxBom` exit 0 → `evidencia/e2e_financiero_y_bom.txt`.

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Fallo 1 (CU71 no compila) | TODO, fuera del mandato (no es lint/longitud) | dueño de transparencia (R9) adapta el test a `ContextoSesion` |
| Fallo 2 (ámbito B-39) | TODO, fuera del mandato (cambia autorización) | dueño de aportes declara el ámbito |
| Fallo 3 (humo 55→57) | TODO, fuera del mandato (cambia una aserción) | dueño de R9 confirma los sellos y sube la cifra |

## Conflictos y divergencia de ramas
- nice-mayer vs dev (`da44e755c`): **0 conflictos**; dev es ancestro de nice-mayer (282 commits adelante): es fast-forward.
- nice-mayer vs test (`f729a5b56`): **0 conflictos**; el árbol resultante es idéntico al de nice-mayer.
- test tiene 21 commits que dev no: son merges de PR desde dev (más `e9bb04278` y `07fc69719`, ya contenidos); **sin diferencia de contenido** respecto de dev.
- dev tiene 3 commits que test no (`da44e755c`, `a192f4912`, `c60208604`, GU-F5): 17 archivos, solo `apps/backoffice/e2e-real/` y docs/capturas de GU-F5. Al mergear nice-mayer a ambas, dev y test quedan iguales.

## Evidencia
```text
$ git merge-tree --write-tree --name-only origin/claude/nice-mayer-29szbv origin/dev   -> exit=0
$ git merge-tree --write-tree --name-only origin/claude/nice-mayer-29szbv origin/test  -> exit=0
$ psql -f sql/50_verificacion/prueba_humo.sql
FALLA · R-AUD-01 57 de 55 tablas selladas
$ ./gradlew testBarrido   (antes de partir)
CU71SnapshotTitularRolRealTest.java:59: error: incompatible types: UUID cannot be converted to ContextoSesion
tamano-archivo: ... CU14ContraAsientoTest.java  595 lineas (limite 300)   (y 5 más)
$ ./gradlew contractTest --continue
MatrizDeAutorizacionContratoTest > rechaza: ... FAILED
 "aportes GET /aportes/participantes/{participanteId}/obligaciones-abiertas (listarMisObligacionesAbiertas) ... sin ambito declarado"
$ ./gradlew <4 modulos>:spotlessCheck check testBarrido test webTest integrationTest jacocoTestCoverageVerification --continue  (despues de partir)
exit=0 · BUILD SUCCESSFUL in 4m 34s
nucleo-financiero:integrationTest tests=528 fail=0 (linea base 528) · cumplimiento 356 (356) · notificaciones 92 (92) · tarifas 132 (132)
```
Índice completo en `evidencia/`.

## No cubierto
- Jobs que el contenedor no puede correr: `app-integracion` y `release-ios` (macOS 15 + simulador iOS), `imagenes` (bootJar + docker build + Trivy; no se intentó por tiempo), `dependencias` (OSV-Scanner), gitleaks y Trivy del job `seguridad` (solo corrió `cyclonedxBom`), `e2e` (solo en main), f7 humo Postman (la CI misma lo saltea sin backend vivo).
- `e2e-financiero` corrió sin el servicio Kafka que la CI levanta; ejecutó 1 test.
- Transparencia: ninguna prueba ni piso de cobertura se ejercitó (no compila). Puede haber fallos ocultos detrás del fallo 1.
- Testcontainers corrió con Ryuk deshabilitado (para no bajar su imagen de Docker Hub).
- No se re-corrió la regresión completa de todos los módulos después de la partición: sí la de los 4 módulos tocados (los demás no cambiaron).

## Desvíos del plan
- Entorno: `corepack` no alcanzaba `repo.yarnpkg.com` (ENOTFOUND, ENVIRONMENT); resuelto con `COREPACK_NPM_REGISTRY=https://registry.npmjs.org`. Docker no estaba levantado; se arrancó `dockerd`; Postgres desde `mirror.gcr.io/library/postgres:16`.
- La 1ª corrida del job `codigo` falló por `generateJooq` contra `127.0.0.1:5433` (ENVIRONMENT: faltaba `BD_URL_ADMIN`, que ci.yml declara globalmente en la línea 40). Se repitió con la variable.
- La partición de los 6 archivos la escribieron 3 subagentes en lotes disjuntos (sin Gradle); compilación y pruebas las corrió la sesión principal.

## Riesgos residuales
- Artefactos generados comprometidos desfasados del generador (la CI no los compara, así que no rompen): las cabeceras `clientes/dart/*/lib/aportaya_cliente_*.dart` (exports nuevos) y `packages/simulado/ejemplos/` (4 ejemplos nuevos de aportes; `asignarRolesUsuarioInterno.json` cambia). No se commitearon.
- La base compartida de CU03 usa un pool estático de 2 hilos que abre y cierra `@BeforeAll/@AfterAll` de cada clase: correcto con clases en serie (configuración actual); se rompería si JUnit paralelizara clases.

## Decisiones y ambigüedades
- «esquema ×2» se interpretó como aplicar `sql/aplicar.sql` dos veces sobre la misma base (idempotencia) más las semillas ×2 del job `base`. Confirmar con Pablo.
- No corregí los fallos 1-3 porque el mandato limita a correcciones mecánicas de lint/longitud: cambiar un test, una aserción o una declaración de autorización no lo es.
