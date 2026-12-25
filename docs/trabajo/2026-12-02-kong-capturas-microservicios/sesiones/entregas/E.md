# Entrega — Lote E (orden de carpetas) · solo H2.S1 (Mapa)

> **AVANCE DEL LOTE EN ESTE TURNO: 2 / 2 — 100 %** (alcance: H2.S1.M1 y H2.S1.M2). H2.S2 y H2.S3 siguen en
> `TODO` a propósito: esperan que entren #574 y #588 a #591.

- Rama: `claude/kong-e-mapa`, desde `origin/dev`. Se fast-forwardeó a `f9d5a5977` (#592) antes de medir.
- Rol: `sesiones/EJECUTOR.md`. Ejecutores: EJEC-E1 (ronda 1), EJEC-E2 (ronda 2, sobre el veredicto `60323a3c6`) y EJEC-E3 (ronda 3, sobre `cf3d7950c`). El alcance vino de la orden del orquestador; no hay `lote-E.md`.
- Peldaño: `DISCOVERED` (regla 30). El trabajo es de análisis: no se movió ni se modificó ningún archivo
  fuera de `docs/trabajo/2026-12-02-kong-capturas-microservicios/`.

| ID | Microtarea | Estado | Comando del DoD | Evidencia |
|---|---|---|---|---|
| H2.S1.M1 | Mapa origen → destino de las 48 entradas versionadas de la raíz: 12 se mueven (11 cambian de ruta y `herramientas/` recibe `tools/`), 36 se quedan con su motivo, 0 choques de destino, 6 ambigüedades (AMB-E1 a E6) | HECHO | `bash docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H2.S1.M1-mapa.sh` → exit 0, que incluye `git ls-files \| cut -d/ -f1 \| sort -u \| wc -l` → 48; `ls -d infra docs/planes … herramientas/extraer_anexos.py` → 7 × `No such file or directory` | `evidencia/H2.S1.M1.txt`, `evidencia/H2.S1.M1-mapa.sh` · `inventario/mapa-carpetas.md` §1 |
| H2.S1.M2 | Referencias por ruta (ronda 2). 21 patrones: 13 por ruta (incluido `evidencia/` amplio, que no suma) y 8 transversales. Los transversales nuevos son F1 (`cd`/`working-directory`/`-f` sin barra) y F2 (raíz por profundidad dentro de `despliegue/`); además, nombre suelto ahora ve `Path.of(`. Total 11 446 líneas: 8 773 históricas, 238 del trabajo activo y 2 435 en otros archivos vivos. Hay 339 fuera de comentario. Las roturas están en §2.3, con F1 (5 líneas de `ci.yml`), F2 (13 líneas en 12 archivos), NB1 (los 4 tests que buscan la raíz por carpeta), NB2 (`ci.yml:433`) y NB3 (`verificar_seguridad.py:88`). AMB-E1 anota la consecuencia F2. El kill-test ampliado de H2.S2.M4 está escrito y hoy ve los 8 testigos | HECHO | `python3 docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H2.S1.M2-referencias.py [--lista]` → exit 0 · `python3 docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H2.S2.M4-kill-test.py` → `RESULTADO: parteA=2653 parteB_mal=0 testigos_ciegos=0`, exit 1 (esperado antes de mover) · con `--simular-infra` → parte B 13 de 13 `MAL` | `evidencia/H2.S1.M2.txt`, `evidencia/H2.S1.M2-lista.txt`, `evidencia/H2.S1.M2-referencias.py`, `evidencia/H2.S2.M4-kill-test.py`, `evidencia/H2.S2.M4-kill-test.txt` · `inventario/mapa-carpetas.md` §2.2, §2.3 y §2.5 |

## Ambigüedades (detalle en `inventario/mapa-carpetas.md` §1.3)

- **AMB-E1**: `→ infra/`, ¿con subcarpeta o aplanado? Supuesto: con subcarpeta (`infra/despliegue/`, …).
  Consecuencia (ronda 2, F2): con ese supuesto hay que reescribir las 13 líneas de `despliegue/` que suben niveles
  hasta la raíz (`../..`, `.parent.parent…`), porque cada una necesita subir un nivel más.
- **AMB-E2**: el proyecto Gradle `:bd`, ¿`:infra:bd` o se conserva `:bd` reapuntando el directorio?
  139 líneas nombran `:bd` o `bd:<tarea>`. Supuesto: se conserva `:bd`. La API de Gradle no se verificó todavía.
- **AMB-E3**: mover `sql/` rompe convenciones documentadas: «Estructura del repositorio.md»,
  `repository-boundaries.md`, ADR-025 y ADR-032. ¿Se edita el ADR o se escribe uno nuevo?
- **AMB-E4**: ¿`evidencia/` de la raíz va a `docs/evidencia/` o a la evidencia de cada trabajo (regla 20 §1)? Hay
  E2E del backoffice y ensayos que **escriben** en `evidencia/` de la raíz.
- **AMB-E5**: `carga/` (k6), ¿va a `infra/` o a `herramientas/`?
- **AMB-E6**: hay rutas fuera del repo: la autoactualización de `reconstruir-si-cambio.sh` en el host
  (`/opt/aportaya/repo/despliegue/host/…`) y la configuración de Coolify. Requiere un paso coordinado en el
  host (infraestructura compartida).

Todas se confirman con Pablo o el orquestador. Ninguna se resolvió por conveniencia.

## No cubierto

- Los conteos son de `f9d5a5977`, **sin** #574 ni #588 a #591. Antes de H2.S2 hay que re-correr el script.
  #574 agrega `despliegue/kong/**` y edita `settings.gradle.kts`, `ci.yml`, `docker-compose.coolify.yml` y
  `scripts/generar_compose.py`, así que el conteo de `despliegue/` va a subir.
- La configuración de Coolify y del host (`/opt/aportaya/`) no se puede inspeccionar desde el repo. Puede haber
  rutas que `git grep` no ve (AMB-E6).
- La separación entre comentario y uso funcional es heurística. La tabla §2.3 del mapa salió de leer a
  mano las 320 líneas fuera de comentario. Una ruta citada solo en un comentario que en realidad se ejecuta
  (por ejemplo, un heredoc) podría haber quedado clasificada como prosa.
- No se ejecutó Gradle, Docker ni CI: no corresponde a H2.S1 y está prohibido en este lote.

## Desvíos del plan

- El DoD de H2.S1 en el PLAN nombra `inventario/carpetas.md`. La orden del orquestador pide
  `inventario/mapa-carpetas.md`, y se usó ese nombre. No se editó el PLAN.md (es del orquestador).
- El DoD de H2.S1.M2 dice `grep -rn`. Se usó `git grep -n -I -E` desde un script versionado en `evidencia/`
  para que el conteo sea reproducible sobre el árbol versionado y no lea `node_modules` ni archivos ignorados.
- Se agregaron seis patrones transversales que el DoD no pedía (nombre suelto, variable, `../`, `/x/`, `COPY`,
  línea propia). Sin ellos, el kill-test de H2.S2.M4 (`(^|[^/])(despliegue|…)/`) **no ve**
  `BaseDePrueba.java` (`resolve("sql")`), `COPY bd bd`, `/sql/` de CODEOWNERS ni `$RAIZ/evidencia/…`.
  Se recomienda ampliar ese kill-test en H2.S2.M4.

## Hallazgos registrados, no arreglados (regla 00 §3.2)

- `entregables/secretos-ios.md` se cita en `.github/workflows/ci.yml:621`, `:751` y `:812`, pero no existe.
- `plataforma/comun-pruebas/.../BaseDePrueba.java:125` detecta la raíz del repo por la presencia de `sql/`.
  Al mover `sql/`, todas las pruebas con Testcontainers fallan hasta que se reescriba.

## Ronda 2 (EJEC-E2), respuesta al veredicto `sesiones/veredictos/E.md`

| Punto del revisor | Qué se hizo | Dónde |
|---|---|---|
| F1 `cd sql` | Patrón transversal `cd`/`working-directory`/`-f`/`--file`/`-C`/`pushd` sin barra, para las 9 carpetas. Hoy encuentra exactamente `ci.yml:114`, `:235`, `:846`, `:916` y `:1031`, más 10 líneas de docs | mapa §2.1, §2.2 y §2.3 · `H2.S1.M2.txt` |
| F2 raíz por profundidad | Patrón con pathspec sobre las carpetas que se mueven. Encuentra las 13 líneas en 12 archivos que listó el revisor, y queda anotado en AMB-E1 | mapa §1.3, §2.2 y §2.3 |
| Kill-test ampliado | `H2.S2.M4-kill-test.py`. Parte A: referencias por nombre. Parte B: profundidad contra niveles. Más 8 testigos. Hoy ve los 8: F1, F2 compose, F2 `crear-topicos`, `resolve("sql")`, `Path.of("seeders")`, `COPY bd bd`, CODEOWNERS `/sql/` y `$RAIZ/evidencia` | mapa §2.5 · `H2.S2.M4-kill-test.txt` |
| NB1 a NB3 | Los 4 tests que buscan la raíz por carpeta quedan marcados como rotura. Se agregaron `ci.yml:433` y `verificar_seguridad.py:88`. Nombre suelto ahora ve `Path.of(` | mapa §2.3 |

- Desvío de la ronda 2: el script de referencias ahora excluye los archivos del propio lote E, que citan las rutas
  que miden. Por eso la base de la ronda 2 es `60323a3c6`, que es `f9d5a5977` más el commit del veredicto.
- No cubierto en la ronda 2: el kill-test se corrió solo sobre el árbol de hoy, que tiene que dar FAIL. No se pudo
  ejercitar su exit 0, porque eso exige hacer los movimientos de H2.S2, que están prohibidos en este lote. La parte B se
  ejercitó contra la simulación `--simular-infra`.

## Ronda 3 (EJEC-E3), respuesta al veredicto de REV-E2 (`cf3d7950c`)

| Punto del revisor | Qué se hizo | Evidencia |
|---|---|---|
| **Bloqueante:** `COPY sql /sql` (`despliegue/Dockerfile.esquema:19`) excluido como «contenedor» | Se quitó la excepción `COPY \S+ /sql` de `CONTENEDOR`. En `COPY`/`ADD` solo se descarta el último argumento (el destino) y los orígenes se evalúan como rutas del repo. Una línea se descarta solo si, quitados destino y fragmentos de contenedor, no queda ninguna ruta del repo. La línea ya estaba en el mapa (§2.3, fila `Dockerfile.esquema:19,20`). Ahora además es testigo | `H2.S2.M4-kill-test.txt`: `ENCONTRADO [A] COPY sql /sql (origen del repo): despliegue/Dockerfile.esquema:19`. La parte A pasa de 2653 a 2654 |
| Formas no detectadas: `context: ./sql`, `cwd: seeders`, `--project-dir carga` y `$(dirname "$0")/..` de un nivel | El patrón de directorio de trabajo suma `context`, `cwd`, `working_dir`, `workdir` (con `:` o `=`), `chdir(`, `--project-dir` y `--directory`, con `./` opcional. La parte B ve cualquier `..` y clasifica por dónde aterriza (`INT`/`OK`/`MAL`), así que el ascenso de un nivel queda cubierto | `--autotest`: 16/16 PASS, en un repo git temporal, sin tocar este repo (`git status --short` solo muestra el script modificado) |
| Correr de nuevo y pegar la salida | Autotest, kill-test y `--simular-infra` | `H2.S2.M4-kill-test.txt`: `AUTOTEST: 16/16 PASS`; `RESULTADO: parteA=2654 parteB_mal=0 testigos_ciegos=0` (exit 1, esperado antes de mover); simulando `infra/`, `parteB_mal=13` |

- Hoy la parte B ve 20 líneas y no 13. Las 7 nuevas son ascensos internos (`../observabilidad`, `../nginx`,
  `.parent / "reglas.yml"`), clasificados `INT`: se mueven con su carpeta y no hay que reescribirlas.
- No cubierto en la ronda 3: el exit 0 del kill-test sigue sin ejercitarse, porque exige los movimientos de H2.S2,
  que están prohibidos en este lote. Las formas sintéticas se ejercitaron solo en el repo temporal del autotest.

---

# Entrega — Lote E · H2.S2 (Movimientos) y H2.S3 (Verificación) — EJEC-E4

- Rama: `claude/kong-e-movimientos`, desde `origin/dev` = `f590d2e29` (#591). Trae de `claude/kong-e-mapa` (#594)
  el inventario, el kill-test y este archivo. Corre en la Mac de Pablo, en un worktree aislado.
- Alcance (decisiones de Pablo, orden del orquestador): grupo docs → `docs/` (AMB-E4: `evidencia/` → `docs/evidencia/`);
  `bd/` → `infra/bd/` conservando el nombre Gradle `:bd` (AMB-E2); `carga/` → `infra/carga/` (AMB-E5);
  `tools/` + `herramientas/` → `herramientas/`. **No se mueven** en este PR: `sql/` (AMB-E3), `despliegue/` (AMB-E6) y
  `seeders/` (lo toca #588; lo mueve un PR posterior).

| ID | Microtarea | Estado | Comando del DoD | Evidencia |
|---|---|---|---|---|
| H2.S2.M1 | `git mv` de `planes/`, `entregables/`, `evidencia/`, `PROGRESO.md` y `PENDIENTES.md` a `docs/` (177 renames, R100) | HECHO | `git log --follow --name-status --oneline -3 -- <archivo movido>` (4 archivos, uno por carpeta) → exit 0, cada uno muestra el `R100` y los commits previos con la ruta vieja | `evidencia/H2.S2.M1.txt` |
| H2.S2.M2 | `git mv bd infra/bd` y `git mv carga infra/carga`; `settings.gradle.kts` conserva `include(":bd")` y agrega `project(":bd").projectDir = file("infra/bd")` (API `ProjectDescriptor.setProjectDir(File)`, verificada en https://docs.gradle.org/current/javadoc/org/gradle/api/initialization/ProjectDescriptor.html; wrapper 9.7.1) | HECHO | `./gradlew projects` → `BUILD SUCCESSFUL`, exit 0, `project ':bd' - /infra/bd` | `evidencia/H2.S2.M2.txt` |
| H2.S2.M3 | `git mv tools/extraer_anexos.py herramientas/extraer_anexos.py`. Sin choque de nombres: `herramientas/` solo tenía `aliado_simulado/` y `proveedor_simulado/`; no hubo ambigüedad que registrar | HECHO | `ls herramientas` → `aliado_simulado extraer_anexos.py proveedor_simulado`, exit 0; `ls tools` → `No such file or directory` | `evidencia/H2.S2.M3.txt` |
| H2.S2.M4 | Reescribir las referencias vivas: 459 reemplazos en 222 archivos con `evidencia/H2.S2.M4-reescribir.py` (rutas ancladas en la raíz) y a mano los casos con variable, relativos y por nombre: `COPY infra/bd infra/bd` (`despliegue/Dockerfile:35`), `$RAIZ/docs/evidencia` (`despliegue/ensayos/arranque/lib.sh:16`, `scripts/entrega_simulada.sh:10,21`), `../../docs/evidencia/` (2 E2E del backoffice, 5 líneas), `../../docs/planes/` (READMEs de aportes, erp y publicidad), `$(pwd)/infra/carga/k6` (README de k6), `R / "docs/planes"` (`verificar_boveda.py`, `verificar_carriles.py`, `verificar_maqueta.py`), `ci.yml:433` → `docs/evidencia/**/*.png`, `verificar_seguridad.py:88` sin `"planes"` (ya lo cubre `docs`), `.dockerignore` sin la línea `planes` (ya la cubre `docs`), `docs/Arquitectura/dependency-impact.yaml` (`infra/bd/**`, `docs/planes/**`, …). CODEOWNERS y `.gitignore` no nombran rutas movidas. Ningún test busca la raíz por una carpeta movida (los de NB1 buscan `sql/` y `seeders/`, que se quedan) | HECHO | `python3 evidencia/H2.S2.M4-kill-test-e4.py` → `RESULTADO: parteA=0 parteB_mal=0`, exit 0 · el mismo contra un export de `origin/dev` → `parteA=442`, exit 1 (no está ciego) · autotest del original 16/16 PASS · reescritura en seco → 0 · `verificar_boveda/carriles/maqueta/seguridad/frontend.py` exit 0 · catálogo de operaciones regenerado = lo reescrito | `evidencia/H2.S2.M4.txt`, `evidencia/H2.S2.M4-kill-test-e4.py`, `evidencia/H2.S2.M4-reescribir.py` |
| H2.S3.M1 | Gradle configura con todos los movimientos y la reescritura | HECHO | `./gradlew projects` → `BUILD SUCCESSFUL`, exit 0, `project ':bd' - /infra/bd`; `./gradlew :bd:tasks --group "base de datos"` → lista `aplicar`, `humo`, `reset`…, exit 0 | `evidencia/H2.S3.M1.txt` |
| H2.S3.M2 | Los 7 compose del repo, solos y en las combinaciones que documentan sus cabeceras (`base`+`observabilidad`, `base`+`servicios`, `base`+`servicios`+`kong/replicas`, `coolify`+`ensayos/arranque/servicios.override`). Más los pasos 6h y 6e de `ci.yml`. Los `.yml` de `despliegue/kong/` con `services:` son config declarativa de Kong, no compose | HECHO | `docker compose -f <cada uno> config -q` → 10 de 10 exit 0. `generar_compose.py --coolify` + `git diff --exit-code` → sin deriva. `generar_k8s.py` exit 0. `observabilidad` lleva `GRAFANA_ADMIN_PASSWORD=relleno-de-validacion`, solo para interpolar (es `:?` a propósito) | `evidencia/H2.S3.M2.txt` |
| H2.S3.M3 | CI del PR #597 en verde | HECHO | `gh pr checks 597` → exit 0: 17 pass, 2 skipping (los dos «punta a punta», que no aplican: no hay impacto financiero y uno corre solo en `main`), 0 fail. Ningún flaky hizo falta re-correr | `evidencia/H2.S3.M3.txt` |

- PR: https://github.com/PabloArauzCaballero/PasanakuBackend/pull/597 (draft a `dev`).
- **AVANCE EJEC-E4: 7 / 7 — 100 %** (H2.S2.M1–M4, H2.S3.M1–M3). La ronda 2 reabrió H2.S2.M4 y volvió a cerrarla (ver abajo). H2.S3.M3 se re-verifica con la CI de la ronda 2.
- Peldaño (regla 30): `TESTED`. Hay evidencia local (Gradle, compose, gates en Python, kill-test exit 0) y la CI del PR está completa en verde.
  No es `REGRESSION_VERIFIED` hasta que pase la revisión independiente.

## Ronda 2 (veredicto REV-E4 en `beebf4075`: FAIL solo en H2.S2.M4)

| ID | Corrección | Estado | Comando del DoD | Evidencia |
|---|---|---|---|---|
| H2.S2.M4 (r2) | Se corrigieron los 30 enlaces `](docs/trabajo/…)` de `docs/PROGRESO.md` (líneas 11–97 y 346) a `](trabajo/…)`: desde `docs/` apuntaban a `docs/docs/trabajo/…`. El kill-test e4 suma la **Parte C**, que revisa los enlaces Markdown relativos dentro de cada archivo movido (`git diff -M` contra la merge-base con `origin/dev`). Cada enlace queda MAL (resolvía desde la carpeta vieja y ya no resuelve), OK o PREVIO (ya roto antes). `--autotest` suma 4 testigos, con `docs/PROGRESO.md` entre ellos. También se corrigió el comentario de `ci.yml:437` (`docs/evidencia/`) | HECHO | Antes del arreglo, kill-test e4 → `parteC_mal=30`, exit 1. Después → `parteA=0 parteB_mal=0 parteC_mal=0`, exit 0 (31 enlaces revisados: 30 OK y 1 MAL en histórico). `--autotest` → `4/4 PASS`. Autotest del original → `16/16 PASS` | `evidencia/H2.S2.M4-ronda2.txt` |

- Se revisaron con el mismo criterio **todos** los archivos movidos (los 68 `.md` renombrados). Solo aparecen los
  30 de `docs/PROGRESO.md` y `docs/evidencia/carril-R/ESTADO.md:1` (`](../../docs/trabajo/2026-10-08-endurecimiento-integral/REPORTE.md)`).
  Ese último **queda como está**: es evidencia histórica de un trabajo cerrado y no se reescribe. La Parte C lo lista aparte y
  no lo cuenta como falla.
- **Merge de `origin/dev`** (#588 y #590, sin conflictos): la CI del PR no corría porque GitHub lo marcaba `CONFLICTING`. El merge trajo 5 referencias nuevas a `planes/21`. Se reescribieron en el modelo y se regeneraron los derivados con `generar_ddl.py`, `generar_semillas.py` y `catalogo_de_datos.py --escribir`. Eso cambió 1 `COMMENT` generado en `sql/60_semillas/24-metadata-comentarios.sql`: es regeneración, no una edición a mano. Después del merge el kill-test e4 sigue en exit 0 (§6 de `H2.S2.M4-ronda2.txt`).
- **H2.S3.M3 (ronda 2)**: CI de #597 sobre e3689444c → 16 pass, 2 skipping y 1 fail. El fail es «Release iOS (macOS)»: en el intento 1 cayó `deep_link_test 02`, que es BR-22 (`docs/trabajo/2026-12-04-correcciones-pre-build/INVENTARIO.md`), flaky conocido del MVP que también está rojo en dev. Se re-corrió una vez con `gh run rerun --failed`. El intento 2 se canceló sin ejecutar ningún paso. Se anota como **ajeno (BR-22)** y no como rojo del lote; no se re-corrió más. Evidencia: `evidencia/H2.S3.M3-ronda2.txt`.
- Límite de la Parte C: solo revisa los enlaces `](…)` de los `.md` movidos. Los enlaces de archivos no movidos que apuntan a
  rutas movidas los cubre la Parte A (texto anclado y `../X` con resolución). Los wikilinks `[[…]]` los cubre `verificar_boveda.py`.

## No cubierto (EJEC-E4)

- En local no se corrió ninguna suite de Gradle, Flutter ni E2E: las corrió la CI del PR (H2.S3.M3), en verde. No se verificó
  aparte que los dos E2E de captura del backoffice hayan escrito en `docs/evidencia/` (el artifact `f6b` no se inspeccionó).
- En local no se construyó ninguna imagen. En la CI, el job «bootJar y docker build» (que hace `COPY infra/bd infra/bd`) pasó.
- `./gradlew bd:reset` y las demás tareas `bd:*` no se ejecutaron (levantan PostgreSQL). Solo se comprobó que el proyecto `:bd`
  resuelve en `infra/bd` y que lista sus tareas.
- Host y Coolify (AMB-E6) no aplican: `despliegue/` y `docker-compose.coolify.yml` no se movieron.

## Desvíos (H2.S2.M4)

- **El kill-test se ajustó más allá de excluir `sql/`, `despliegue/` y `seeders/`.** La orden pedía ajustarlo solo para
  eso. Con solo esa exclusión da 972 líneas sobre esta rama, y la mayoría no son rutas viejas. Por eso se escribió una
  copia, `H2.S2.M4-kill-test-e4.py`, que deja intacto el original de #594 y declara cada ajuste en su docstring:
  1. sin el patrón «Gradle :bd»: por AMB-E2 el nombre `:bd` se conserva y `./gradlew bd:reset` sigue siendo correcto
     (43 líneas en la corrida del original, §4 de `H2.S2.M4.txt`; reescribirlas no corresponde);
  2. `carga` cuenta solo como `carga/k6`: «carga/vacío/error» y «carga/dato/error» aparecen en skills y código;
  3. `tools` cuenta solo como `tools/extraer_anexos`: `tools/integrations` y «tools/platforms» son de skills de terceros;
  4. `evidencia/` anclado cuenta solo si nombra una de las 28 entradas de la vieja `evidencia/` de la raíz (o `**`).
     El resto es la `evidencia/` de cada trabajo (reglas 10, 20, 40 y skills). `$RAIZ/evidencia` y `../evidencia` siguen contando;
  5. un `../X` que existe resuelto desde la carpeta del archivo es un enlace válido. Ejemplo:
     `docs/operacion/branch-protection.md` → `../entregables/` = `docs/entregables/`, que ahora existe;
  6. `docs\X` (ruta de Windows) se lee como `docs/X`;
  7. se suman como históricos toda `*/evidencia/*` (salidas literales de otros trabajos, como
     `docs/auditoria-produccion/evidencia/`) y `docs/auditoria-recursos/01-comparacion-archivos.md`, que es una foto
     con SHA-256 y bytes por ruta. Reescribirlos los falsearía.
  - Para que el ajuste no esconda nada, la evidencia incluye la corrida contra un export de `origin/dev`: `parteA=442`, exit 1, y ve
    `COPY bd bd` y `$RAIZ/evidencia`. También incluye la corrida del original sin ajustar sobre esta rama (§4 de `H2.S2.M4.txt`).
  - **Confirmar con el orquestador** que estos siete ajustes son aceptables. Si no lo son, la alternativa es reescribir
    prosa que no nombra rutas (por ejemplo, «carga/vacío/error»), y eso cambia la semántica (regla 00 §1.6).
- **`scripts/verificar_boveda.py`**: con `planes/` dentro de `docs/`, la bóveda de Obsidian (raíz `docs/`) empezó a revisar
  sus wikilinks y encontró 7 rotos que ya existían. Ejemplos: `[[disenar-frontend]]` es una skill, y `[[18 Fichas de carril]]`
  es un nombre parcial. Se conservó el alcance que tenía el gate excluyendo `docs/planes/` del chequeo de wikilinks, y se dejó
  el porqué en un comentario. Arreglar esos 7 enlaces queda **pendiente** como microtarea aparte (no se hizo «de paso»).
- `.dockerignore`: se borró la línea `planes` en vez de reescribirla, porque `docs` ya excluye `docs/planes`.

## Hallazgos registrados, no arreglados (EJEC-E4)

- `docs/entregables/secretos-ios.md` (antes `entregables/…`), citado en `ci.yml`, sigue sin existir. Ya estaba roto en dev.
- Hay 7 wikilinks rotos en `docs/planes/` (lista en el desvío de arriba).
- En el export de `origin/dev`, `verificar_boveda.py` da 2 FALLAS (CU-134) que en el worktree no aparecen. Es la normalización
  Unicode del nombre al extraer el tar en macOS: es del entorno, no del repo.

## Pendiente fuera de este PR

- **`seeders/` → `infra/seeders/`**: lo mueve un PR posterior, cuando mergee #588 (toca `seeders/dev`).
- `sql/` y `despliegue/` se quedan (AMB-E3, AMB-E6).

---

# Ronda seeders (H2.S2.M5) — EJEC-E5

- Rama: `claude/kong-e-seeders`, desde `origin/claude/kong-e-movimientos` (#597), con merge de `origin/dev` (trae #588).
  Sin rebase y sin force. Corre en la Mac de Pablo, en un worktree aislado.
- PR: https://github.com/PabloArauzCaballero/PasanakuBackend/pull/600 (draft, base `claude/kong-e-movimientos`).
- Microtarea nueva del orquestador: **H2.S2.M5 — mover `seeders/` a `infra/seeders/`**. Su DoD es el kill-test con exit 0.

| ID | Microtarea | Estado | Comando del DoD | Evidencia |
|---|---|---|---|---|
| H2.S2.M5 | `git mv seeders infra/seeders` y reescritura de sus referencias vivas. Son 270 reemplazos en 164 archivos con `evidencia/H2.S2.M5-reescribir.py`, más 4 a mano: `generar_semillas.py` `ORIGEN`, `verificar_seguridad.py` `RAIZ / "infra/seeders"`, `SegregacionDeFuncionesTest` (`Path.of("infra", "seeders", …)` y la raíz buscada por `infra/seeders`) y `.dockerignore`. También se reescriben las 6 líneas `planes/21` → `docs/planes/21` que trajo #588 | HECHO | `python3 evidencia/H2.S2.M5-kill-test-e5.py` → `RESULTADO: parteA=0 parteB_mal=0`, exit 0 · contra el árbol previo al movimiento → `parteA=274`, exit 1 (no está ciego) | `evidencia/H2.S2.M5.txt`, `evidencia/H2.S2.M5-kill-test-e5.py`, `evidencia/H2.S2.M5-reescribir.py` |

## Referencias que trajo #588 a rutas que #597 ya había movido (listadas aparte)

Son 6 líneas, todas `planes/21` → `docs/planes/21`:
- 3 fuentes: `docs/entidades/14_publicidad_campanas.puml:577`, `docs/entidades/14_publicidad_campanas.md:136` y
  `docs/Modelos/Entidades/14 - Publicidad y Campañas/publicacion_comercial.md:58`.
- 3 generadas, que se regeneraron: `docs/catalogo-de-datos.md:9686`, `servicios/auditoria/.../catalogo-datos.json:80076`
  (con `catalogo_de_datos.py --escribir`) y `sql/60_semillas/24-metadata-comentarios.sql:5020` (con `generar_ddl.py`).

#588 no trajo referencias nuevas a `bd/`, `evidencia/` de la raíz, `entregables/`, `carga/k6` ni `tools/`. El kill-test E4
después del merge dio exactamente esas 6.

## Resto del DoD

- `./gradlew projects :bd:generarSemillas` → `BUILD SUCCESSFUL`, exit 0, `project ':bd' - /infra/bd`, `total: 7820 filas de semilla`.
  Antes de lanzar Gradle, `pgrep -fl GradleWrapperMain` salió vacío.
- `docker compose … config -q`: 10 de 10 dan exit 0. Son los mismos 7 compose y combinaciones que en H2.S3.M2.
- Generadores sin deriva: `generar_semillas.py`, `generar_ddl.py`, `catalogo_de_datos.py --escribir` y
  `generar_compose.py --coolify`, más `git diff --exit-code` sobre `sql/`, los catálogos y los compose de Coolify, dan exit 0.
- `verificar_seguridad`, `verificar_pruebas_web`, `verificar_carriles`, `verificar_maqueta`, `verificar_narrativas` y
  `verificar_boveda` dan exit 0.
- Kill-test original de #594: exit 1 a propósito, porque mide `sql/`, `despliegue/` y `:bd`. El testigo `Path.of("seeders")`
  quedó CIEGO, es decir, reescrito. Las 39 líneas con `seeders/` sin `infra/` están todas en la foto histórica
  `docs/auditoria-recursos/01-comparacion-archivos.md`.
- CI: ver «CI (H2.S2.M5)» abajo.

## Desvíos (H2.S2.M5)

- **El PR apilado no dispara `ci.yml`**, que solo corre en `pull_request` a `main`, `dev` y `test`. Se lanzó por
  `workflow_dispatch` sobre la rama (`gh workflow run ci.yml --ref claude/kong-e-seeders`). En cambio,
  `boveda-y-esquema.yml` sí corre en el PR.
- **Variante del kill-test**: `H2.S2.M5-kill-test-e5.py` es la copia de la variante E4 con un solo cambio: `seeders`
  vuelve a `N` y a las relativas. Su autotest da 11/16, porque los 5 FAIL son casos de `sql/` y de `carga`, excluidos
  por diseño. La variante E4 da 9/16 y el original 16/16.
- `verificar_seguridad.py` usa `RAIZ / "infra/seeders" / …` y no `RAIZ / "infra" / "seeders"`, porque esta segunda
  forma la lee el patrón «nombre suelto» como `seeders` en la raíz. Es la misma forma que usó E4 (`R / "docs/planes"`).
- **Error propio, corregido**: para regenerar la nota de `publicacion_comercial` se corrió `generar_boveda.py`, y quedaron
  32 notas nuevas sin seguimiento que entraron en `75d92aacf` con `git add -A`. Subieron el conteo a 353 entidades y la
  primera corrida de `boveda-y-esquema` (run 47372359669) falló en `verificar_boveda`. Se quitaron en `301a00cfc`, sin
  force. Ahora `docs/Modelos` es igual a `origin/dev` salvo la línea `planes/21`.

## No cubierto (H2.S2.M5)

- En local no se corrieron los tests Java que leen la semilla (`SegregacionDeFuncionesTest`, `AlarmasContratoTest`,
  `MatrizDeAutorizacionContratoTest`). `:servicios:identidad:test` necesita PostgreSQL en 5433 para `generateJooq`, y
  los `*ContratoTest` corren en otra tarea. Los ejercita la CI.
- No se ejecutó ninguna tarea `bd:*` que necesite base (`bd:semillas`, `bd:dev`).
- No se construyó ninguna imagen en local. `.dockerignore` ahora excluye `infra/seeders`.

## CI (H2.S2.M5) — EN ROJO por 2 jobs que este cambio no causa

`ci.yml` no corre en un PR con base `claude/kong-e-movimientos`. Se lanzó por `workflow_dispatch` sobre `838776c2c`
(run 47373043030). `boveda-y-esquema.yml` se lanzó igual (run 47373705836): **success**, incluida la siembra real en PostgreSQL
corrida dos veces.

- **PASS (13)**: detectar impacto, formato y compilación, contratos, bóveda y esquema, base efímera con semillas y permisos,
  OSV, Frontend Flutter + Angular, cinco corredores, bootJar + docker build, punta a punta financiero, goldens Linux y
  navegación iOS. Esta última salió `cancelled` en la primera corrida y pasó en la única re-corrida.
- **FAIL `Release iOS (macOS)`**: falla `deep_link_test 02 deep link con la app abierta navega sin reiniciar` (TimeoutException del Finder).
  El mismo job falla en `dev` (run 47369251510, merge de #588). Es preexistente: el PR solo cambia 2 comentarios en `apps/movil`.
- **FAIL `Dependencias, secretos e imagen` · 19b gitleaks**: con `workflow_dispatch`, gitleaks recorre la historia
  completa (3405 commits) y no el rango del PR. Encuentra 13 hallazgos, todos en `docs/trabajo/**` de commits ajenos (por
  ejemplo `sesiones/entregas/G.md`, `40f6f3265`). Sobre los commits propios del PR, `gitleaks detect --log-opts="--no-merges
  origin/claude/kong-e-movimientos..HEAD --first-parent"` da `5 commits scanned … no leaks found`. Clase: `ENVIRONMENT`, por
  el disparador. Es determinista, así que no se re-corrió.
- Por eso **no** se comentó «EJECUTOR: listo para revisión 1». Destrabarlo depende del orquestador: aceptar estos dos rojos
  como ajenos, o correr la CI cuando #597 entre a dev y este PR pase a tener base `dev`.
