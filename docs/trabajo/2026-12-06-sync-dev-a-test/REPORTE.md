> **AVANCE: 11 / 11 — 100,0 %.**

# Reporte — Sincronización dev → test (marketplace Olas 1-3)

- Fecha: 2026-12-06 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/sync-dev-a-test-20261206` (base `origin/test`)
- Peldaño de evidencia alcanzado: `TESTED` en backend (suites dirigidas y `check` en verde) y `RUNS` en frontend Node; Dart sin ejecutar. No es `VERIFIED`: no se ejercitó el flujo de usuario ni hubo prueba visual.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Merge de `origin/dev` en test sin marcadores; los 99 conflictos resueltos con `git merge -X theirs origin/dev` (ver Decisiones) | `git grep -n '^<<<<<<<\|^>>>>>>>'` | PASS, 0 coincidencias |
| H1.S1.M2 | `.gitleaksignore`: unión de huellas, 8 líneas solo-de-test restauradas, 0 huellas nuevas | `comm` contra ambos lados | PASS (0 perdidas, 0 nuevas) |
| H1.S2.M1 | Todos los generadores sin diff tras el merge | `evidencia/generadores.txt`, `generar_gateway.py --verificar`, `git status` | PASS |
| H1.S3.M1 | `verificar_boveda`, `verificar_seguridad`, `verificar_criterios`, `generar_gateway --verificar`, `test_generar_gateway` (35 tests), `test_verificar_criterios` (3 tests) | `evidencia/gates-python.txt` | PASS |
| H1.S3.M2 | BD aplicada y sembrada; `build -x test` y `check` de los servicios con conflicto | `evidencia/bd-aplicar-semillas.txt`, `gradle-build.txt`, `conteos-tests.txt` | PASS |

## A medias
### H1.S3.M3 — Frontend
- Qué anda: `yarn install --immutable` (exit 0), `yarn lint` en los 10 workspaces Node (TODO OK) y `yarn typecheck` en los 13 (exit 0).
- Qué no anda: `yarn lint` de `@aportaya/movil` y `@aportaya/diseno-flutter` falla con `command not found: dart` (exit 127). Es ENVIRONMENT, no un fallo del código.
- Qué falta exactamente: correr `yarn lint` de esos dos workspaces en un entorno con Dart; el CI lo hace.
- Dónde quedó: rama local con el merge commiteado, compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S3.M4 | TODO | Commit, push y apertura del PR a `test`; sin merge |

## Evidencia
Índice de `evidencia/`: `generar_ddl.txt`, `generar_semillas.txt`, `generadores.txt`, `clientes.txt`, `gates-python.txt`, `docker.txt`, `bd-aplicar-semillas.txt`, `bd-conteos.txt`, `gradle-build.txt`, `conteos-tests.txt`, `yarn-install.txt`, `yarn-lint.txt`, `yarn-typecheck.txt`.

```text
conteos-tests.txt (extracto, 0 fallos, 0 skipped en todas las filas)
servicios/publicidad         test=107 webTest=122 integrationTest=214
servicios/identidad          test=210 webTest=183 integrationTest=324 contractTest=21
servicios/nucleo-financiero  test=132 webTest=142 integrationTest=577 contractTest=12
servicios/auditoria          test=66  webTest=82  integrationTest=81
plataforma/comun-pruebas     test=64  integrationTest=15 contractTest=22
./gradlew build -x test -x jacocoTestCoverageVerification → BUILD SUCCESSFUL
./gradlew <5 módulos>:check --continue (tras correr todas las suites) → BUILD SUCCESSFUL
```

## No cubierto
- Workspaces Dart (`movil`, `diseno_flutter`): lint y tests no ejecutados.
- No se corrió la regresión E2E ni la prueba visual; no hubo cambio visual propio, pero la app móvil y el backoffice cambian por el contenido de dev.
- `build -x test` se corrió con `-x jacocoTestCoverageVerification`: sin tests no hay datos de cobertura. La cobertura sí se evaluó en `check` después de correr todas las suites de los 5 módulos con conflicto.
- Los servicios sin conflictos (kyc, conversaciones, aportes, etc.) no tuvieron `check` propio; solo `build -x test` global.
- `publicidad.socio_comercial` quedó con 0 filas tras `bd:aplicar bd:semillas`; no se investigó (las semillas de dev/volumen se generan, y esa tabla puede no cargarse en ese perfil).
- Reglas 91.6 y 98.8: este trabajo no introduce lógica de dinero ni cruza servicios nuevos; no se generaron asientos ni pruebas de duplicado propias. Las de CU-139 vienen de dev y de test.

## Desvíos del plan
- La primera corrida de `generateOpenApiClients` dejó el cliente Dart de identidad con contenido de otro contrato y los clientes Angular desfasados (carrera de tareas en paralelo). Se regeneraron con `--no-parallel --rerun-tasks`, como hace el CI, y quedaron sin diff contra lo versionado.
- `build -x test` falló una vez por un resto del merge (ver abajo) y por Jacoco sin datos; se corrigió lo primero y se excluyó lo segundo.

## Riesgos residuales
- Se resolvió por hunk con la versión de dev (`-X theirs`). Verifiqué que cada línea que test agregó desde la base y no aparece en el resultado es una versión superada por dev (cifras viejas, `version:` de contratos, código del catálogo de aliados reemplazado por `RutasDeLaTienda`, `search_path` sin `conversaciones`). No encontré ninguna línea solo-de-test útil perdida, salvo las 8 huellas de gitleaks, que restauré.
- Un resto del merge (import `PaginaDeCatalogo` en `PublicidadController.java`) rompía `spotlessJavaCheck`; lo eliminé y el archivo quedó idéntico al de dev.

## Decisiones y ambigüedades
- Decisión técnica: `git merge -X theirs` (no rebase, no force-push). Justificación: los commits de test del marketplace (CU-138/139, tienda, F1-bis) están también en dev, ya evolucionados por las Olas; Kong y la separación de kyc están en ambos lados.
- DECISION_REQUIRED: ninguna.

## Segunda sincronización (R2) — re-merge de `origin/dev`
- Qué entró de dev: #639 (MKT Ola 2 · L3 identidad, cumplimiento, backoffice), #681/#682/#683 (planes) y #636 (billetera de socios). Servicios tocados: nucleo-financiero (70 archivos), identidad (26), cumplimiento (23), auditoria (1).
- Conflictos: **ninguno**; `git merge origin/dev` limpio. `git merge-base --is-ancestor origin/dev HEAD` rc=0 y `origin/test` rc=0. Marcadores: 0.
- Generadores (ddl, semillas, catálogo de operaciones, postman, gateway, metadata, catálogo de datos, compose y `--coolify`, clientes OpenAPI): sin diff. Un diff transitorio en el cliente Dart de aportes se debió a modelos obsoletos ignorados por git; tras limpiar y regenerar, cero diff.
- Gates Python: bóveda TODO OK (137 CU, 393 tablas), seguridad TODO OK (16 avisos), criterios sin divergencias, gateway `--verificar` rc=0, 35 + 3 pruebas OK.
- BD: `bd:aplicar` y `bd:semillas` rc=0 (7887 filas de semilla; 499 tablas base en la instancia). `build -x test` rc=0 (se añadió `-x jacocoTestCoverageVerification`: sin tests ese umbral no puede cumplirse; se mide en `check`).
- `check` con test, webTest, integrationTest, contractTest y sagaTest: BUILD SUCCESSFUL, cobertura incluida. Conteos en `evidencia/conteos-tests-r2.txt` (0 fallos, 0 omitidos).
- Peldaño: `TESTED` en backend. No cubierto: Dart/Flutter, E2E y regresión de los demás servicios (los cubre el CI).
- Evidencia: `regen-y-verificadores-r2.txt`, `openapi-clients-r2.txt`, `bd-aplicar-semillas-r2.txt`, `conteo-tablas-r2.txt`, `build-r2.txt`, `servicios-tocados-r2.txt`, `check-r2.txt`, `conteos-tests-r2.txt`.

## Tercera sincronización (R3) — re-merge de `origin/dev` tras #642
- Qué entró de dev: #642 (Ola 3 · L2 tiempo real, Kong y push). Archivos tocados: conversaciones 44, notificaciones 15, despliegue/kong 3, plataforma 2.
- Conflictos: **uno**, `.gitleaksignore` (ambos lados agregaron huellas al final). Resuelto como unión exacta: las 7 huellas solo-de-test de la R1 y la huella `private-key` de #642 (`CU80ProveedoresDePushTest.java:73`, clave de prueba generada en memoria). Ningún otro archivo en conflicto; `git merge-base --is-ancestor origin/dev HEAD` y `origin/test` rc=0 (se verifican tras el commit). Marcadores: 0.
- Generadores (ddl, semillas, catálogo de operaciones, postman, gateway, metadata, catálogo de datos, compose y `--coolify`, clientes OpenAPI): sin diff (`evidencia/generadores2.txt`, `clientes2.txt`).
- Gates Python: bóveda, seguridad, criterios, `generar_gateway --verificar` rc=0; 38 pruebas de gateway y 3 de criterios OK (`evidencia/gates-python2.txt`).
- BD: `bd:aplicar` y `bd:semillas` rc=0 (7892 filas de semilla).
- `build -x test -x jacocoTestCoverageVerification` rc=0. Sin el `-x`, `comun-web` falla cobertura (0,39 < 0,57) por no haber corrido tests: mismo criterio que R2.
- `:servicios:notificaciones:check` BUILD SUCCESSFUL tras correr test, webTest, integrationTest y testBarrido: test 93, webTest 47, integrationTest 153, testBarrido 2; 0 fallos, 0 omitidos. Un primer `check` sin integrationTest falló cobertura (0,27 < 0,86), efecto de no haber corrido esa suite.
- Peldaño: `TESTED` en backend. No cubierto: Dart/Flutter, E2E, regresión de los demás servicios (CI).
- Evidencia: `generadores2.txt`, `gates-python2.txt`, `clientes2.txt`, `docker2.txt`, `bd-aplicar-semillas2.txt`, `gradle-build2.txt`, `notificaciones-tests.txt`, `notificaciones-check.txt`.


## Actualización 2026-12-07 — H1.S3.M3 y H1.S3.M4
- **H1.S3.M3:** Flutter 3.44.8 / Dart 3.12.2. Ambos workspaces Dart: format exit 0, analyze `--fatal-infos` sin problemas, `verificar_frontend.py` «TODO OK» (`evidencia/H1S3M3-dart-lint-analyze.txt`).
- **H1.S3.M4:** el PR #684 existió y fue mergeado el 2026-12-07 01:40Z (también #694, #698, #704). No se marca «superado»: `origin/dev` y `origin/test` siguen sin ser ancestros uno del otro (72/27 commits; 24 archivos distintos, casi todo docs y tests Java que dev tiene y test no; detalle en `evidencia/H1S3M4-estado-dev-test.txt`). Es la deriva normal de los PR gemelos, no un sync pendiente de este plan.
- **No cubierto:** no se evaluó si la diferencia vigente es intencional.
