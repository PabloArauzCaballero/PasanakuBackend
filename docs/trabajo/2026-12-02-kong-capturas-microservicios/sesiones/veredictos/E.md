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
