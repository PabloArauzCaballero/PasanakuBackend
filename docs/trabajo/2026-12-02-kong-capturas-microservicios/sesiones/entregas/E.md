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
| H2.S2.M4 | Reescribir las referencias vivas | TODO | kill-test ajustado → exit 0 | — |
| H2.S3.M1 | Gradle | TODO | `./gradlew projects` exit 0 | — |
| H2.S3.M2 | Compose | TODO | `docker compose -f <cada uno> config -q` exit 0 | — |
| H2.S3.M3 | CI | TODO | `gh pr checks <n>` | — |

## Pendiente fuera de este PR

- **`seeders/` → `infra/seeders/`**: lo mueve un PR posterior, cuando mergee #588 (toca `seeders/dev`).
- `sql/` y `despliegue/` se quedan (AMB-E3, AMB-E6).
