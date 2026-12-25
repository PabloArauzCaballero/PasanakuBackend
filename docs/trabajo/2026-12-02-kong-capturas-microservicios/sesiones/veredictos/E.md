# Veredicto del revisor — Lote E (PR #594)

## Ronda 1

> **REVISOR: FAIL** — H2.S1.M1 PASS; H2.S1.M2 FAIL. La lista de referencias no tiene dos clases
> de referencias vivas que rompen la CI y los ensayos o scripts del host cuando se haga el movimiento.

- Revisado: `fa8f2a05f` (rama `claude/kong-e-mapa`) el 2026-12-03. Lo revisó REV-E1, un revisor independiente que no escribió la entrega.
- Método: el revisor corrió por su cuenta los `git ls-tree`/`git grep` de los dos scripts de evidencia sobre la rama.
  El sandbox del revisor no deja ejecutar scripts que invocan `git` por dentro. Por eso, en vez de
  `bash H2.S1.M1-mapa.sh` y `python3 H2.S1.M2-referencias.py`, se corrieron uno por uno los mismos comandos y los mismos
  regex, excluyendo los 7 archivos que agrega el PR. No se usó Gradle ni Docker.

| ID | Veredicto | Comando del revisor | Salida (recortada) | Motivo |
|---|---|---|---|---|
| H2.S1.M1 | **PASS** | `git ls-tree --name-only HEAD \| wc -l`; cotejo manual entrada por entrada contra §1.1 y §1.2; `ls -d infra docs/planes docs/entregables docs/evidencia docs/PROGRESO.md docs/PENDIENTES.md herramientas/extraer_anexos.py docs/infra`; `git ls-files infra docs/planes docs/entregables docs/evidencia \| wc -l` | `48`. Hay 12 que se mueven y 36 que se quedan, y cada una tiene su motivo; no falta ninguna. Los 8 destinos dan `No such file or directory` y `0` archivos versionados. `ls docs` no tiene choques por mayúsculas. `herramientas/` = `aliado_simulado proveedor_simulado` | El mapa está completo y ningún destino choca con algo existente. |
| H2.S1.M2 | **FAIL** | (a) `git grep -n -I -E '(^\|[^/[:alnum:]_.-])<ruta>/' -- . ':!<7 archivos del PR>' \| wc -l` por ruta; (b) `git grep -n -I -E '(cd\|pushd\|working-directory:…)[[:space:]…]+(sql\|despliegue\|…)'`; (c) `git grep -n -I -E '(\.\./\.\.\|parent\.parent\|parents\[[0-9]\])' -- despliegue carga bd seeders tools` | (a) `sql/` 8164, `despliegue/` 1320, `planes/` 840, `seeders/` 463, `PROGRESO.md` 15+1, `PENDIENTES.md` 13+1 → **los conteos reproducen**. (b) `ci.yml:114`, `:235`, `:846`, `:916` y `:1031` → `cd sql && psql … -f aplicar.sql`. (c) 13 líneas en 12 archivos: `compose/base.yml:56` (`../..:/repo:ro`) y `:266` (`context: ../..`), `alertas/evaluar_alarmas.py:35`, `diagnosticos/definer_estatico.py:13`, `diagnosticos/diagnostico_definer.sh:9`, `ensayos/alarmas/ensayo_alarmas.sh:15`, `ensayos/arranque/lib.sh:13`, `ensayos/barrido_de_logs.py:62`, `ensayos/ciclo_central_stack.sh:23`, `ensayos/integracion/correr.sh:15`, `ensayos/restauracion/ensayo_restauracion.sh:18`, `ensayos/rotacion/ensayo_rotacion.py:45` y `host/crear-topicos.sh:21` | Los conteos del script son reproducibles, pero **la lista no está completa**. **F1:** `cd sql` aparece 5 veces en `ci.yml` (en 4 jobs que aplican el esquema) y no tiene barra, así que ningún patrón lo cuenta. 4 de esas líneas (114, 846, 916 y 1031) no figuran en el mapa ni en `H2.S1.M2-lista.txt`. Al mover `sql/`, la CI se rompe, y el kill-test de H2.S2.M4 tampoco lo ve. **F2:** los scripts y el compose que están *dentro* de `despliegue/` calculan la raíz del repo por profundidad relativa. Con el supuesto de AMB-E1 (`infra/despliegue/…`) suben un nivel menos, así que `RAIZ` resuelve a `infra/`. Eso rompe los ensayos, `crear-topicos.sh` del host, el `context:` de build y el volumen `/repo` del compose base. El método solo busca rutas que *nombran* la carpeta, y esta clase no la ve. El mapa no la menciona. |

## Hallazgos que no bloquean (los registra el revisor; H2.S2 los tiene que tomar)

- **NB1.** `SegregacionDeFuncionesTest.java:152` (busca `seeders`), `LibroBenchmarkTest.java:231` (`sql`) y
  `EtapaCatalogoRepositorioTest.java:96` (`sql`) **detectan la raíz del repo por la carpeta**, igual que
  `BaseDePrueba.java:125`. Esos archivos sí están en la lista (fila «nombre suelto»), pero ni §2.3 ni
  «Hallazgos» los marcan como rotura. Además, `SegregacionDeFuncionesTest.java:29` (`Path.of("seeders", …)`) no coincide
  con el regex de «nombre suelto», porque busca `Path(` y no `Path.of(`.
- **NB2.** `ci.yml:433` sube como artifact `evidencia/**/*.png` de la raíz. Después de mover la carpeta, esa ruta queda obsoleta,
  aunque no rompe el build.
- **NB3.** `scripts/verificar_seguridad.py:88` excluye `"planes"` por nombre. Después de mover, esa exclusión ya no apunta a nada.
- **NB4.** `.gitleaksignore` no tiene huellas sobre rutas que se mueven (0 entradas). No hay riesgo por ese lado.

## Puntos 3 a 5 de la orden

| Punto | Resultado |
|---|---|
| AMB-E1 a E6 | **PASS**. Las 6 están registradas con la pregunta, el supuesto tomado («sin confirmar» donde corresponde) y a quién confirmarlas (Pablo / orquestador). Ninguna se resolvió por conveniencia. Las citas existen: ADR-025:94,100 y ADR-032:18,24 (`psql -f sql/aplicar.sql`), `repository-boundaries.md:7`, `Estructura del repositorio.md:59,64`, `lib.sh:16` (`$RAIZ/evidencia/carril-D3`), `restaurar-sesion-visual.e2e.ts:40,50` y `caso-de-cumplimiento.e2e.ts:134` (`../../evidencia/`), `reconstruir-si-cambio.sh:38` (`/opt/aportaya/repo/despliegue/host/…`). AMB-E1 tiene que mencionar además la consecuencia F2: con subcarpeta, todo `../..` interno sube un nivel menos. |
| Hallazgos para H2.S2 | **PASS**. `BaseDePrueba.java:125` → `while (actual != null && !Files.isDirectory(actual.resolve("sql")))`. `entregables/secretos-ios.md` → `No such file or directory` y no está en `git ls-files`. `ci.yml:621`, `:751` y `:812` lo citan. |
| Alcance | **PASS**. `git diff --stat origin/dev...HEAD` → 7 archivos, todos bajo `docs/trabajo/2026-12-02-kong-capturas-microservicios/`. No hay movimientos, código ni lockfiles. Un grep de correos, números de 7 dígitos o más, claves privadas y JWT sobre las líneas agregadas da 0. |

## Qué hace falta para PASS

1. Agregar a §2.2/§2.3 (y al script, como patrón transversal) la clase `cd <carpeta>` / `working-directory`, con
   las 5 líneas de `ci.yml`.
2. Agregar la clase «raíz por profundidad relativa dentro de una carpeta que se mueve», con las 13 líneas de (c), y
   anotar en AMB-E1 que el supuesto de subcarpeta obliga a reescribirlas.
3. Recomendado: ampliar el kill-test de H2.S2.M4 para que vea las dos clases, y marcar NB1 en §2.3.

## Ronda 2

> **REVISOR: FAIL.** F1, F2 y NB1 a NB3 quedan incorporados, y `--simular-infra` funciona. Pero el kill-test
> da un **falso negativo sobre una referencia viva**: deja afuera `despliegue/Dockerfile.esquema:19` (`COPY sql /sql`)
> por considerarla una «ruta de contenedor». Además no ve 3 de las 6 formas testigo que agregó el revisor.

- Revisado: `f96b72552` (rama `claude/kong-e-mapa`) el 2026-12-03. Lo revisó REV-E2, un revisor independiente.
- Método: el sandbox no deja correr `python3 <script>` a secas. Se corrió `python3 -I <ruta absoluta>/H2.S2.M4-kill-test.py`.
  Las búsquedas de F1 y F2 se hicieron con `git grep` propio. Los testigos se agregaron como archivos temporales
  (`git add -N`) y se restauraron después: `git status --short` vacío. No se usó Gradle ni Docker.

| ID | Veredicto | Comando del revisor | Salida (recortada) | Motivo |
|---|---|---|---|---|
| F1 | **PASS** | `python3 -I …/H2.S2.M4-kill-test.py`; `git grep -n -I -E '(context:\|cwd[:=]\|--project-dir\|--directory\|-C\|chdir\(\|working_dir:\|workdir)…(sql\|seeders\|…)' -- . ':!docs/trabajo' ':!evidencia' ':!planes'` | `ENCONTRADO F1 cd sql en ci.yml: …:114, :235, :846, :916, :1031`. La búsqueda de otras formas sin barra da **0 líneas** | Las 5 líneas están en el mapa (§2.3, fila F1) y el kill-test las ve. Hoy no hay otras formas vivas sin barra. |
| F2 | **PASS** | Kill-test, parte B; `git grep -n -I -E '(dirname\|__file__\|BASH_SOURCE\|\.\.["/ )]\|parent\|rootDir\|projectDir)' -- bd seeders carga tools planes entregables herramientas`; `git grep -E '\.\./(scripts\|servicios\|…)' -- despliegue bd seeders carga tools sql` | Parte B: 13 líneas, todas `OK`. Fuera de `despliegue/` solo aparecen `bd/build.gradle.kts:7` (`rootProject…`, no sube niveles) y `mkdir(parents=True)` (no es una ruta). Las referencias relativas a carpetas hermanas que se quedan dan **0** | Las 13 líneas están en §2.3. Ninguna otra carpeta que se mueve calcula la raíz por profundidad. |
| Kill-test, testigos | **FAIL** | Se agregaron 7 testigos temporales: `working-directory: seeders` (`pages-landing.yml`), `bd/testigo.sh` con `../../sql` y `$(dirname "$0")/..`, `Path.of("planes")` en un `.java`, y `despliegue/testigo.yml` con `context: ./sql`, `cwd: seeders` y `--project-dir carga` | Parte A pasa de 2653 a **2656** (cd/wd +1, nombre suelto +1, relativa +1). Parte B: `MAL bd/testigo.sh:2`. **No se detectaron** `context: ./sql`, `cwd: seeders`, `--project-dir carga` ni el `$(dirname "$0")/..` de un solo nivel | Se detectaron los 3 testigos que pidió el orquestador. No se detectaron 4 formas. Hoy ninguna de esas 4 existe viva, así que solas no bloquearían. |
| Kill-test, exclusión de contenedor | **FAIL** | Salida del kill-test: `contenedor (no se reescriben): … despliegue/Dockerfile.esquema:19 …`; `sed -n 19p despliegue/Dockerfile.esquema` | `COPY sql /sql` | **Falso negativo sobre una referencia viva.** El origen `sql` de ese `COPY` es una ruta del contexto de build, o sea del repo, no del contenedor. `CONTENEDOR` (`COPY \S+ /sql\b`) quita la línea entera. Si H2.S2 no la reescribe, el kill-test igual da exit 0 y la imagen del esquema (el job que corre antes del despliegue) no se construye. El mapa sí la lista (§2.3), pero el guard no la protege. |
| `--simular-infra` | **PASS** | `python3 -I …/H2.S2.M4-kill-test.py --simular-infra` | `Parte B (F2) simulando infra/: 13 lineas suben niveles, 13 NO llegan a la raiz` y `RESULTADO: parteA=2653 parteB_mal=13 testigos_ciegos=0` | Marca las 13 como rotas si se mueven sin reescribir. Funciona como debe. |
| NB1 a NB3 | **PASS** | `grep -nE 'NB1\|NB2\|NB3' inventario/mapa-carpetas.md` | Líneas 196 a 198: NB1 con los 4 tests (y `:29` `Path.of`) marcados como **Rotura**, NB2 `ci.yml:433` y NB3 `verificar_seguridad.py:88` | Están incorporados. `Path.of(` se sumó a «nombre suelto». |
| Alcance | **PASS** | `git diff --name-only origin/dev...HEAD \| grep -v '^docs/trabajo/2026-12-02-kong-capturas-microservicios/'`; grep de PII y secretos sobre `git diff 60323a3c6 HEAD` | 0 archivos fuera de alcance; 0 coincidencias | Solo hay docs del trabajo. No hay código, lockfiles ni movimientos. |

### Qué hace falta para PASS

1. **Bloquea.** Que `CONTENEDOR` no excluya el **origen** de un `COPY`/`ADD`. Lo que va después del `COPY` y
   antes del destino es una ruta del repo. Por ejemplo, excluir solo el destino (`\s/sql\b$`) y volver a evaluar el resto de la línea.
   Agregar `COPY sql /sql` de `Dockerfile.esquema:19` como caso testigo.
2. **No bloquea, pero se recomienda.** Ampliar el patrón F1 con `context:\s*\./?`, `cwd:`, `--project-dir` y `--directory`, y la parte B
   con el ascenso de un solo nivel (`dirname …/..`, `.parent` simple con `__file__`) para los archivos con profundidad 1 (`bd/`, `carga/`, `tools/`).

## Ronda 3

> **REVISOR: PASS.** El kill-test ya ve el origen `sql` de `COPY sql /sql` y sigue ignorando solo el destino.
> El autotest da 16/16, y las salidas de la corrida de hoy y de `--simular-infra` coinciden con las declaradas.
> De 6 formas testigo propias, 5 se detectan. La sexta, `os.path.join(RAIZ, "carga")`, no se detecta, pero hoy no tiene ninguna ocurrencia viva en el repo: no bloquea.

- Revisado: `cf9f744dc` (rama `claude/kong-e-mapa`) el 2026-12-03. Lo revisó REV-E3, un revisor independiente.
- Método: `python3 -I <ruta absoluta>/H2.S2.M4-kill-test.py`, porque el sandbox no deja la forma relativa. Las ediciones
  y los testigos temporales se restauraron al terminar (`git checkout --` / `git rm --cached` + `rm`): `git status --short` vacío.
  No se usó Gradle ni Docker.

| ID | Veredicto | Comando del revisor | Salida (recortada) | Motivo |
|---|---|---|---|---|
| Origen de `COPY` | **PASS** | Kill-test sobre el árbol; después, copia temporal con `Dockerfile.esquema:19` reescrita a `COPY infra/sql /sql` y vuelta a correr | Árbol: `ENCONTRADO [A] COPY sql /sql (origen del repo): despliegue/Dockerfile.esquema:19`, `parteA=2654`. Reescrita: `parteA=2653`, y la línea 19 pasa a `solo-contenedor` (queda solo el destino `/sql`) | Detecta el origen y deja de contar la línea cuando se reescribe: solo se ignora el destino. |
| `--autotest` | **PASS** | `… --autotest` | `AUTOTEST: 16/16 PASS` | Corre en un repo temporal y no deja nada en este. |
| Testigos del revisor | **PASS** (con 1 que no bloquea) | Testigos temporales: `despliegue/testigo.yml` (`context: ./sql`, `cwd: seeders`, `k6 --project-dir carga`, `COPY --chown=app:app seeders /seeders`), `bd/testigo.sh` (`$(dirname "$0")/..`) y `scripts/testigo_r3.py` (`os.path.join(RAIZ, "carga")`) | Parte A pasa de 2654 a **2658** (directorio de trabajo +3, y el `COPY --chown` +1). Parte B: `OK bd/testigo.sh:2` hoy y `MAL` con `--simular-infra` (`parteB_mal=14`). `os.path.join(RAIZ, "carga")` **no se detecta** (nombre suelto queda en 27) | Las 4 formas que fallaron en la ronda 2 ahora se detectan, igual que el `COPY --chown`. **No bloquea:** `join(x, "<carpeta>")` no se detecta, pero `git grep` de `(join\|joinpath\|resolve\|Path\|of\|get\|File)\(…, "<carpeta>"` en el repo vivo solo encuentra `AlarmasContratoTest.java:141`, que es una clave y no una ruta. Se recomienda agregar `join(` al patrón «nombre suelto». |
| Corrida de hoy y `--simular-infra` | **PASS** | Las dos corridas | Hoy: `parteA=2654 parteB_mal=0 testigos_ciegos=0`, parte B con `20 lineas; 13 a la raiz, 7 internas, 0 MAL`. Simulando `infra/`: `0 a la raiz, 7 internas, 13 MAL`, `parteB_mal=13` | Coinciden con `H2.S2.M4-kill-test.txt` (líneas 25, 38, 71, 75 y 97). |
| Sin regresión | **PASS** | `git ls-tree --name-only HEAD \| wc -l`; `grep` de F1, F2, NB1 a NB3 y AMB-E1 a E6 en el mapa | `48`; las 12 marcas siguen | Lo que pasó en las rondas 1 y 2 sigue en pie. |
| Alcance | **PASS** | `git diff --name-only origin/dev...HEAD \| grep -v '^docs/trabajo/2026-12-02-kong-capturas-microservicios/'`; grep de PII y secretos sobre `git diff cf3d7950c HEAD` | Vacío; `0` | Solo hay docs del trabajo. |

---

## Ronda 1 — movimientos (#597)

> **REVISOR: FAIL** — 6 de 7 microtareas PASS; **H2.S2.M4 FAIL**: `docs/PROGRESO.md` quedó con 30 enlaces Markdown
> rotos por la mudanza (resolvían en `dev`, no resuelven en el head). Ninguno de los dos kill-tests los ve.

- Revisado: `d91d72828` (rama `claude/kong-e-movimientos`), 2026-12-04, por REV-E4 (revisor independiente, Mac de Pablo,
  worktree aislado). No escribió el código; re-ejecutó cada DoD. El encabezado de arriba (rondas 1–3 del mapa, #594) se
  copió tal cual de `origin/claude/kong-e-mapa` para que esta rama no choque con ese archivo al integrar.
- Scripts del revisor (fuera del repo, solo lectura sobre el árbol): (a) kill-test ORIGINAL de #594 con `N` sin `sql`,
  `despliegue` ni `seeders`, más un clasificador por línea; (b) **diferencial**: toda ruta citada con un nombre movido
  (`planes|entregables|evidencia|bd|carga|tools|PROGRESO|PENDIENTES`, con `\` normalizado a `/`) que resuelve en
  `origin/dev` (desde la raíz o desde la carpeta del archivo, con el archivo en su ruta vieja) y no resuelve en el head;
  (c) **enlaces relativos dentro de los 187 archivos movidos** (`../x`, `./x`, `](x)`), resueltos desde la carpeta vieja
  en `dev` y desde la nueva en el head.

| ID | veredicto | comando | salida recortada | motivo |
|---|---|---|---|---|
| H2.S2.M1 | **PASS** | `git log --follow --name-status --oneline -3 -- docs/planes/informe.md` | `R100 planes/informe.md docs/planes/informe.md` y antes `ec2f89bea … M planes/informe.md` | La historia se conserva. |
| H2.S2.M2 | **PASS** | `git log --follow … -- infra/bd/build.gradle.kts`; `./gradlew projects` | `R100 bd/build.gradle.kts infra/bd/build.gradle.kts`, antes `b2d91e70e A bd/…`; `project ':bd' - /infra/bd`, `BUILD SUCCESSFUL`, exit 0 | `include(":bd")` + `projectDir = file("infra/bd")`; `infra/bd` arma rutas desde `rootProject`, no desde su carpeta. |
| H2.S2.M3 | **PASS** | `git log --follow … -- herramientas/extraer_anexos.py`; `ls tools` | `R100 tools/extraer_anexos.py herramientas/extraer_anexos.py`, antes `452446ac8 A tools/…`; `No such file or directory` | Una sola carpeta, historia conservada. |
| H2.S2.M4 | **FAIL** | (c) enlaces relativos en archivos movidos; confirmación: `python3 -c` sobre `re.findall(r'\]\((docs/[^)#]+)', …docs/PROGRESO.md)` | `tokens relativos revisados: 259 roturas: 31` → 30 en `docs/PROGRESO.md` (líneas 11, 15, 17, 19, 21, 23, 25, 27, 35, 37, 41, 53, 55, 57, 63, 81, 83–86, 89, 92, 93, 96, 97, 346) + 1 en `docs/evidencia/carril-R/ESTADO.md:1`; confirmación: `30` enlaces, `0` resuelven desde `docs/`, `30` desde la raíz | `PROGRESO.md` usaba `](docs/trabajo/…)` relativo a la raíz; movido a `docs/`, GitHub y Obsidian los resuelven a `docs/docs/trabajo/…` (no existe). El archivo **es vivo** según la propia entrega: no está entre los históricos del ajuste 7 y el ejecutor lo reescribió (R099: `planes/19` → `docs/planes/19`, `.\PROGRESO.md` → `.\docs\PROGRESO.md`) pero no tocó estos enlaces. Ningún ajuste los esconde: los dos kill-tests son ciegos a esta forma (parte A busca nombres movidos; parte B excluye `*.md`). Arreglo: `](docs/trabajo/` → `](trabajo/` en esas 26 líneas. |
| H2.S2.M4 — kill-test e4 | **PASS** (reproduce) | `python3 …/H2.S2.M4-kill-test-e4.py` | `RESULTADO: parteA=0 parteB_mal=0`, exit 0 | Reproduce lo declarado. `testigos_ciegos=7` es esperable: los testigos son de `dev`. |
| H2.S2.M4 — kill-test ORIGINAL sin `sql/despliegue/seeders` | **PASS** (todos los hits son falsos positivos) | (a) | `vivas 539 hist 3748 cont 3`: `con barra 478`, `Gradle :bd 50`, `relativa ../ 8`, `anclada /x/ 2`, `PROGRESO/PENDIENTES 1`; parte B `MAL: []`. Clasificados: `OTRO 324`, `VIEJA 118`, `Gradle 50`, `REL-OK 45`, `SIN-TOKEN 2` | Los 118 que nombran una entrada vieja de la raíz están todos en fotos históricas: 113 en `docs/auditoria-recursos/01-comparacion-archivos.md` (tabla SHA-256 por ruta) y 5 en `docs/auditoria-produccion/evidencia/*.txt` (salidas literales). Los 50 `:bd` son el nombre Gradle conservado (y `:bd:tasks` corre). Los 45 `REL-OK` resuelven desde el archivo. Los 324 `OTRO`: `evidencia/` de cada trabajo, `carga/vacío/error`, `tools/` de skills de terceros, prosa. |
| Ajustes 1–7 del kill-test | **PASS** | (b) diferencial sobre todo el árbol, sin `docs/trabajo/`, sin `*/evidencia/*` y sin `01-comparacion-archivos.md` | `45` líneas: todas `evidencia/` genérica (reglas 10/20/40, skills, `.gitignore`, comentarios de goldens que arman `../../docs/trabajo/…/evidencia/`), `├── carga/` de `artifacts/` en una skill, `"carga"` como clave JSON, `/"evidencia/"` en Postman | Ningún ajuste deja pasar una referencia viva rota: `git grep` de `tools/` = solo skills de terceros (`tools/integrations`, `tools/platforms`); `carga/` fuera de `carga/vac\|dato` = prosa y la foto SHA; rutas Windows con `\` = 0 rutas movidas; `blob/<rama>/<movido>` = solo URLs de terceros. |
| H2.S3.M1 | **PASS** | `pgrep -fl GradleWrapperMain` (vacío); `./gradlew projects`; `./gradlew :bd:tasks` | `BUILD SUCCESSFUL in 2s`, exit 0; `aplicar`, `humo`, `reset` listadas, `BUILD SUCCESSFUL in 1s`, exit 0 | De a un Gradle por vez; no se mató ningún daemon. |
| H2.S3.M2 | **PASS** | `docker compose -f <f> config -q` (solo config) | `compose/base.yml`, `coolify/{backoffice,movil,web}.yml`, `ensayos/arranque/infra.yml`, `docker-compose.coolify.yml`: exit 0. Combinados: `base+observabilidad`, `base+servicios`, `base+servicios+kong/replicas`, `coolify+ensayos/servicios.override`: exit 0 | `despliegue/infra.yml` (modelo de infraestructura, no compose), `observabilidad/compose.yml` y `kong/replicas.yml` solos fallan por diseño: sus cabeceras piden combinarlos. `servicios.yml` se generó con `generar_compose.py` (ignorado por git) y se borró. |
| H2.S3.M3 | **PASS** (con 1 que no bloquea) | `gh pr checks 597`; `gh api …/commits/12e8ce60c/check-runs` | Head `d91d72828`: `no checks reported`, exit 1 (0 runs para ese SHA). `12e8ce60c`: 17 `success`, 2 `skipped` (los dos «Punta a punta»), 0 `failure` | `12e8ce60c..d91d72828` solo toca `evidencia/H2.S3.M3.txt` y `entregas/E.md`. El push de este veredicto vuelve a disparar la CI. |
| `verificar_boveda.py` (desvío) | **PASS** — no bloquea | `python3 scripts/verificar_boveda.py`; mutantes `[[NotaQueNoExiste-rev-e4]]` en `docs/` y en `docs/evidencia/` | `TODO OK`, exit 0; mutantes: exit 1 y exit 1 (borrados después) | Antes el rglob de `docs/` no veía `planes/` (estaba en la raíz): excluir `docs/planes/` conserva exactamente ese alcance, y `docs/evidencia`, `docs/entregables`, `PROGRESO` y `PENDIENTES` entran al chequeo (más estricto). Los 7 wikilinks rotos de `docs/planes/` quedan como microtarea aparte, ya anotada. |
| Fuera de alcance | **PASS** | `git diff --name-status -M origin/dev...HEAD -- sql seeders despliegue \| grep -E '^(R\|D)'`; `git diff --stat origin/dev...HEAD -- '*lockfile*' '*.lock' yarn.lock` ; `git diff --name-only origin/dev...HEAD \| grep ^docs/trabajo/` | vacío; vacío; solo `docs/trabajo/2026-12-02-kong-capturas-microservicios` (12 archivos) | `sql/`, `despliegue/` y `seeders/` no se movieron; ningún lockfile; ningún `docs/trabajo/*` viejo reescrito. |
| PII y secretos | **PASS** | `grep` de correos, números de 7–10 dígitos, `eyJ…` y `clave/token/secret = "…"` sobre las líneas agregadas | 0 | — |

### Observaciones que no bloquean

1. `docs/evidencia/carril-R/ESTADO.md:1` — `](../../docs/trabajo/2026-10-08-endurecimiento-integral/REPORTE.md)` resolvía desde
   `evidencia/carril-R/` y ahora apunta a `docs/docs/trabajo/…`. Es evidencia histórica (excluida por el kill-test original), así que se
   anota; si se toca, `../../trabajo/…`.
2. `.github/workflows/ci.yml:437` — el comentario sigue diciendo «las escriben en evidencia/»; la lista de `path` de debajo ya dice
   `docs/evidencia/**/*.png`. Solo comentario.
3. CI sin correr sobre el head `d91d72828` (ver H2.S3.M3).

### Qué se pide para la ronda 2

- Reescribir los 30 enlaces de `docs/PROGRESO.md` (`](docs/trabajo/` → `](trabajo/`) y sumar al kill-test e4 un chequeo de
  **enlaces relativos dentro de archivos movidos** (incluidos `*.md`), con `docs/PROGRESO.md` como testigo.
- Volver a correr la CI sobre el head nuevo.

---

## Ronda 2 — movimientos (#597)

> **REVISOR: PASS** — 7 de 7 microtareas PASS. Queda cerrado el FAIL de la ronda 1 (H2.S2.M4).

- Revisado: `23f1965d9`, 2026-12-04, por REV-E4. Re-ejecuté todo con mis propios scripts. No usé las salidas del ejecutor.

| ID | veredicto | comando | salida recortada | motivo |
|---|---|---|---|---|
| H2.S2.M4 — `docs/PROGRESO.md` | **PASS** | `python3 -c` sobre los `](x)` no-URL de `docs/PROGRESO.md`, resueltos desde `docs/` | `30 30` (30 enlaces, 30 resuelven) | Se cerró el FAIL de la ronda 1. |
| H2.S2.M4 — otros `.md` movidos | **PASS** | Script propio (c) de la ronda 1, `movidos-rel.py`: `../x`, `./x` y `](x)` en los 187 renombres, comparando dev (ruta vieja) con head (ruta nueva) | `tokens relativos revisados: 259 roturas: 1` → `docs/evidencia/carril-R/ESTADO.md:1` | Esa línea es evidencia histórica y ya estaba anotada como «no bloquea». Mi chequeo cubre más formas (259) que la Parte C (31, solo `](x)`). |
| H2.S2.M4 — diferencial | **PASS** | Script propio (b), `diferencial.py`, sobre el head nuevo (con #588 y #590) | Fuera de históricos y de la `evidencia/` genérica quedan 3 líneas: `├── carga/` (×2, skill) y `"carga"` (clave JSON). `git grep 'planes/2[0-9]'` vivo = 0 | Ninguna referencia viva rota, tampoco en lo que trajo el merge. |
| Parte C del kill-test | **PASS** | Mutante: `sed '11s#](trabajo/#](docs/trabajo/#' docs/PROGRESO.md`, después el kill-test e4, después `git checkout -- docs/PROGRESO.md` | `1 MAL vivos` → `MAL docs/PROGRESO.md:11 …`, `RESULTADO: … parteC_mal=1`, exit 1. Sin el mutante: `parteC_mal=0`, exit 0. Restaurado: `git status` limpio | La Parte C detecta el caso. |
| `24-metadata-comentarios.sql` | **PASS** | `generar_ddl.py`, `generar_semillas.py`, `catalogo_de_datos.py --escribir`, después `git diff --stat`. Mutante: volví la línea a `planes/21` y corrí `generar_semillas.py` | Diff vacío. El mutante quedó revertido por el generador (`generar_semillas.py:553` llama a `inyectar_metadata.generar()`) y el diff volvió a vacío | El `COMMENT` sale del modelo (`docs/entidades/14_publicidad_campanas.*` y la ficha), no de una edición a mano de `sql/`. |
| H2.S3.M1 | **PASS** | `pgrep -fl GradleWrapperMain` (vacío), después `./gradlew projects` y `./gradlew :bd:tasks`, de a uno | `project ':bd' - /infra/bd`, `BUILD SUCCESSFUL`, exit 0. Lista `aplicar`, `humo` y `reset`, exit 0 | Sigue igual que en la ronda 1. |
| H2.S3.M2 | **PASS** | `docker compose … config -q`, solo config | 10 de 10 exit 0: 6 solos y 4 combinaciones | Sigue igual. `servicios.yml` se generó y después se borró. |
| H2.S3.M3 | **PASS** | `gh api …/commits/e3689444c/check-runs`; `gh pr checks 597`; `check-runs` de `origin/dev` | `e3689444c`: 16 success, 2 skipped («Punta a punta»), `Release iOS (macOS)` cancelled. En `dev`, `Release iOS (macOS)` = failure | El único no-verde es Release iOS (BR-22, ajeno; también falla en dev). La CI del head `23f1965d9` estaba en curso al revisar. Contra `e3689444c` solo cambian `evidencia/H2.S3.M3-ronda2.txt` y `entregas/E.md`. |
| Alcance | **PASS** | `git diff --stat origin/dev...HEAD -- '*lockfile*' '*.lock' yarn.lock`; `--name-status -M … -- sql seeders despliegue`; `docs/trabajo` tocados; `verificar_boveda.py` | Vacío. En `sql/`, `seeders/` y `despliegue/` no hay ni `R` ni `D`: son 5 `M` de rutas reescritas más el SQL regenerado. Solo `docs/trabajo/2026-12-02-kong-capturas-microservicios`. Bóveda: exit 0 | — |

### No bloquea (sigue de la ronda 1)

- `docs/evidencia/carril-R/ESTADO.md:1`: es evidencia histórica.
- `.github/workflows/ci.yml:437`: el comentario está desactualizado.

---

## Ronda H2.S2.M5 / #600 — seeders → infra/seeders

> **REVISOR: PASS.** H2.S2.M5 queda en PASS por kill-test, alcance y CI. Quedan 2 jobs de macOS en curso. No corrí Gradle: lo prohibió el coordinador porque otra sesión tenía un build en marcha.

- Revisado el head `835199f7b` (merge de `origin/dev` sobre `64cbf8d72`) el 2026-12-04, por REV-E5. Corrí todo yo y no usé las salidas del ejecutor.
- Fila del plan: está en `PLAN.md` de `origin/pablo/plataforma/kong-capturas-microservicios` (`46d2aa48b`), no en esta rama. CA «sin referencias vivas a `seeders/` en la raíz». DoD «kill-test excluyendo solo `sql/` y `despliegue/` → exit 0; CI en verde».

| ID | veredicto | tu comando | tu salida recortada | motivo |
|---|---|---|---|---|
| H2.S2.M5 — kill-test E5 | **PASS** | `python3 …/evidencia/H2.S2.M5-kill-test-e5.py; echo $?` | `Parte A … = 0 (historicas excluidas: 4075; solo-contenedor excluidas: 348)`, `Parte B: 26 …, 0 MAL`, `RESULTADO: parteA=0 parteB_mal=0 testigos_ciegos=7`, exit 0 | Cumple el DoD. |
| Kill-test no ciego | **PASS** | `git archive 75d92aacf` (antes del `git mv`) en un repo temporal, después `…-kill-test-e5.py --raiz <ese repo>` | `Parte A … = 274` (`con barra: 266`, `linea propia: 1`, `nombre suelto: 7`), `ENCONTRADO [A] Path.of("seeders"): …SegregacionDeFuncionesTest.java:29`, exit 1 | Reproduce el 274 de la entrega: el script detecta la ruta vieja. |
| Grep independiente | **PASS** | `git grep -nIE '(^\|[^/[:alnum:]_.-])seeders/' -- . ':!docs/trabajo' ':!sql' ':!despliegue' ':!docs/auditoria-recursos/01-comparacion-archivos.md' \| grep -v infra/seeders` | 1 línea: `docs/evidencia/carril-D3/ENTORNO-E2E.md:77`, que es evidencia histórica. En `sql/` y `despliegue/`: 0 | No queda ninguna referencia viva. Tampoco hay `Path.of("seeders"`, `resolve("seeders")` ni `../seeders`. |
| CI, scripts y build apuntan a la ruta nueva | **PASS** | `git grep -n 'infra/seeders' -- .github '*.gradle*' scripts` | `boveda-y-esquema.yml:85`, `infra/bd/build.gradle.kts:40,46`, `generar_semillas.py:82 ORIGEN = pathlib.Path("infra/seeders")`, `generar_volumen_dev.py:45-46`, `verificar_pruebas_web.py:48` | Ningún workflow, Dockerfile ni `.gradle*` usa la ruta vieja. |
| `git mv` sin cambio de contenido | **PASS** | `git diff -M --name-status origin/dev...HEAD -- infra/seeders seeders`; `git diff -M -U0 … \| grep -E '^[+-][^+-]' \| grep -vc 'seeders/'` | 62 `R`: 55 `R100` y 7 entre `R074` y `R099`. Líneas cambiadas que no son rutas: `0` | Las 7 que no son R100 solo reescriben rutas internas `seeders/` → `infra/seeders/`. |
| Alcance | **PASS** | `git diff -M -U0 origin/dev...HEAD -- . ':!docs/trabajo' \| grep '^[+-]' \| grep -v '^(+++\|---)' \| grep -vc seeders` | `0` | Todas las líneas cambiadas fuera de `docs/trabajo` nombran `seeders`. Los 225 archivos son la reescritura de la ruta y el SQL regenerado (solo cambian los comentarios con la ruta). |
| Tests tocados o debilitados | **PASS** | `git diff -U0 origin/dev...HEAD -- '*Test*' '*test*'` | En Java solo cambian `Path.of("seeders", …)` → `Path.of("infra", "seeders", …)` y `resolve("seeders")` → `resolve("infra/seeders")`. El resto es el script nuevo del kill-test. No hay `@Disabled`, `skip` ni `only` | No se borró ni se debilitó ningún test. |
| Binarios de captura | **PASS** | `git diff --name-only --diff-filter=A origin/dev...HEAD` | 3 archivos, todos en `evidencia/`: `H2.S2.M5-kill-test-e5.py`, `H2.S2.M5-reescribir.py` y `H2.S2.M5.txt` | No se agregó ninguna imagen ni video. |
| Secretos y PII | **PASS** | `grep -ciE 'BEGIN (RSA\|EC\|OPENSSH\|PRIVATE)\|ghp_…\|AKIA…\|xox[bp]-\|@gmail\.com\|@hotmail'` sobre las líneas `+` del diff | `0` | — |
| CI (`gh pr checks 600`) | **PASS** (con 2 en curso) | `gh pr checks 600`; `gh run view 47392546407` / `47392547111 --json headSha,status` | 14 pass, entre ellos «Esquema, semillas y prueba de humo sobre PostgreSQL real», «Base efimera, semillas y permisos», «La boveda y el esquema no divergen», «Formato, reglas propias y compilacion», «bootJar y docker build» y «Los cinco corredores». Hay 3 skipping. `Release iOS (macOS)` y `App — navegación en simulador iOS` siguen pending. Las dos corridas son del head `835199f7b` | Los jobs que siembran desde `infra/seeders` y miden la deriva están en verde. Si Release iOS falla, es BR-22: también falla en `dev` (ronda 2 de #597). |
| Build Gradle local | **BLOCKED** | — | — | No lo corrí por orden del coordinador: otra sesión tenía Gradle y PostgreSQL en uso. La compilación y el humo quedan cubiertos por la CI de arriba. |

### No bloquea

- `…-kill-test-e5.py --autotest` da `11/16 PASS`. Los 5 FAIL son casos sintéticos de `sql` y `carga` (`COPY sql /sql`, `context: ./sql`, `cd sql &&`, `$REPO/sql`, `--project-dir carga`), que la variante E4/E5 excluye a propósito (AMB-E3, AMB-E6 y falsos positivos de `carga`). Los casos de `seeders` (`cwd: seeders`, `working-directory: seeders`) dan PASS. El autotest no se adaptó a la variante. No es parte del DoD, pero conviene corregirlo para que `--autotest` vuelva a dar exit 0.
- La cabecera de `evidencia/H2.S2.M5.txt` mide `301a00cfc` «+1 archivo sin commitear». Yo lo re-ejecuté sobre `835199f7b` y el resultado es el mismo.
