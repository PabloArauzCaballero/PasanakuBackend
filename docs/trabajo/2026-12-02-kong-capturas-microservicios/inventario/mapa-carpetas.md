# Mapa de carpetas de la raíz (H2.S1 — lote E)

- Fecha: 2026-12-03 · Autor: EJEC-E1 (ronda 1), EJEC-E2 (ronda 2: F1, F2, NB1 a NB3 y kill-test del veredicto `sesiones/veredictos/E.md`) · Rama: `claude/kong-e-mapa`
- Base medida: `origin/dev` = `f9d5a5977` (merge de #592). **Nada se movió**: es el insumo de H2.S2.
- Evidencia literal: [`../evidencia/H2.S1.M1.txt`](../evidencia/H2.S1.M1.txt) (mapa, generado por [`H2.S1.M1-mapa.sh`](../evidencia/H2.S1.M1-mapa.sh)) ·
  [`../evidencia/H2.S1.M2.txt`](../evidencia/H2.S1.M2.txt) (conteos) ·
  [`../evidencia/H2.S1.M2-lista.txt`](../evidencia/H2.S1.M2-lista.txt) (archivos) ·
  script [`../evidencia/H2.S1.M2-referencias.py`](../evidencia/H2.S1.M2-referencias.py) ·
  kill-test ampliado [`../evidencia/H2.S2.M4-kill-test.py`](../evidencia/H2.S2.M4-kill-test.py) con su corrida de hoy
  [`../evidencia/H2.S2.M4-kill-test.txt`](../evidencia/H2.S2.M4-kill-test.txt) (§2.5).
- Peldaño: `DISCOVERED` (regla 30). Es un análisis: no hay nada que compile ni que se ejecute.

> El PLAN (H2.S1, DoD) nombra el archivo `inventario/carpetas.md`; la orden del orquestador para
> este lote pide `inventario/mapa-carpetas.md`. Se siguió la orden; ver «Desvíos» en `sesiones/entregas/E.md`.

## 1. Mapa origen → destino (H2.S1.M1)

La raíz de `origin/dev` tiene **48 entradas versionadas** (`git ls-files | cut -d/ -f1 | sort -u`).
`ls -A` muestra además `.git`, que en este worktree es un archivo y no se versiona.
Resultado: **12 se mueven** y **36 se quedan**. Ningún destino existe hoy, así que no hay choque
de nombres: `infra/`, `docs/planes`, `docs/entregables`, `docs/evidencia`, `docs/PROGRESO.md`,
`docs/PENDIENTES.md` y `herramientas/extraer_anexos.py` dan `No such file or directory`
(evidencia M1, líneas 111 a 119).

### 1.1 Se mueven

| # | Origen | Archivos | Destino | Grupo | Nota |
|---|---|---:|---|---|---|
| 1 | `planes/` | 61 | `docs/planes/` | docs | Prosa del plan maestro y los planes de fase. `scripts/verificar_carriles.py`, `verificar_maqueta.py` y `verificar_boveda.py` la leen por ruta (`RAIZ / "planes"`) |
| 2 | `entregables/` | 18 | `docs/entregables/` | docs | Contratos y decisiones de frontend. Hay comentarios de `ci.yml` y del código que lo citan |
| 3 | `evidencia/` | 96 | `docs/evidencia/` | docs | Evidencia de trabajos cerrados (`carril-D3`, `carril-K`, `carril-R`, `H*-*.txt`). Ver AMB-E4 |
| 4 | `PROGRESO.md` | 1 | `docs/PROGRESO.md` | docs | Solo lo citan docs (0 refs funcionales) |
| 5 | `PENDIENTES.md` | 1 | `docs/PENDIENTES.md` | docs | Solo lo citan docs (0 refs funcionales) |
| 6 | `despliegue/` | 59 (+9 de `despliegue/kong/**` con #574) | `infra/despliegue/` | infra | Ver AMB-E1 y AMB-E6 |
| 7 | `bd/` | 1 | `infra/bd/` | infra | Proyecto Gradle `:bd`. Ver AMB-E2 |
| 8 | `sql/` | 474 | `infra/sql/` | infra | Esquema generado. Ver AMB-E3 |
| 9 | `seeders/` | 60 | `infra/seeders/` | infra | Fuente de las semillas (`scripts/generar_semillas.py` → `sql/60_semillas`, `sql/61_dev`) |
| 10 | `carga/` | 8 | `infra/carga/` | infra | Escenarios k6. Ver AMB-E5 |
| 11 | `tools/` | 1 | `herramientas/` (`tools/extraer_anexos.py` → `herramientas/extraer_anexos.py`) | herramientas | Sin refs funcionales; 30 líneas en docs y skills |
| 12 | `herramientas/` | 11 | se queda como **destino** de la unificación | herramientas | `aliado_simulado/` y `proveedor_simulado/`, sin choque con `extraer_anexos.py` |

> La fila 12 cuenta dentro de las 12 porque la unificación la cambia (recibe `tools/`), aunque la
> carpeta no se mueva. Si se cuenta solo lo que cambia de ruta, son 11 orígenes.

### 1.2 Se quedan

| Entrada | Motivo |
|---|---|
| `.agents/`, `.claude/` | Configuración de agentes. El harness y los hooks la buscan en la raíz (`.claude/settings.json`, `.claude/hooks/*`) |
| `.github/` | GitHub solo lee `workflows`, `CODEOWNERS` y `dependabot.yml` en la raíz |
| `.dockerignore`, `.editorconfig`, `.gitattributes`, `.gitignore`, `.gitleaks.toml`, `.gitleaksignore`, `.yarnrc.yml` | Las herramientas los buscan en la raíz. `.dockerignore` acompaña al contexto `.` de `despliegue/Dockerfile` |
| `AGENTS.md`, `CLAUDE.md`, `README.md` | Convención de agentes y de GitHub: se leen en la raíz |
| `build.gradle.kts`, `settings.gradle.kts`, `settings-gradle.lockfile`, `gradle.properties`, `gradle/`, `gradlew`, `gradlew.bat`, `buildSrc/` | Build de Gradle: el wrapper y `buildSrc` tienen que estar en la raíz |
| `package.json`, `yarn.lock`, `turbo.json`, `tsconfig.base.json` | Raíz del workspace de Yarn y Turborepo |
| `docker-compose.coolify.yml` | Compose que lee Coolify. Su ruta está configurada **fuera del repo**, en Coolify, y no se puede verificar desde el código. La propuesta del PLAN no lo mueve. Ver AMB-E6 |
| `apps/`, `packages/`, `servicios/`, `plataforma/`, `clientes/`, `contratos/`, `landing/` | Código, fuera del alcance de H2 («código quieto»). `plataforma/gateway/` desaparece con #574 y `plataforma/` queda con los `comun-*` |
| `docs/` | Destino del grupo docs |
| `scripts/` | La propuesta no lo mueve. Lo nombran `ci.yml`, `.dockerignore` (`!scripts/generar_errores.py`), `despliegue/Dockerfile` (`COPY scripts scripts`) y las skills |
| `postman/` | La propuesta no lo mueve. Colecciones de humo; #574 agrega `postman/kong/` |

### 1.3 Ambigüedades (no resueltas: las confirma Pablo o el orquestador)

| ID | Pregunta | Supuesto que se tomó para contar | A quién confirmar |
|---|---|---|---|
| **AMB-E1** | Para `despliegue/ → infra/`: ¿se conserva la subcarpeta (`infra/despliegue/…`) o se aplana el contenido en `infra/`? Si se aplana, queda un `infra/infra.yml` (hoy `despliegue/infra.yml`) y las subcarpetas `compose/`, `host/`, `kong/` y `ensayos/` se mezclan con `bd/`, `sql/` y `seeders/` **Consecuencia del supuesto (F2, ronda 2):** con subcarpeta, todo archivo de `despliegue/` queda un nivel más hondo, y las **13 líneas en 12 archivos** que calculan la raíz subiendo niveles (`../..`, `.parent.parent…`) pasan a resolver `infra/` en vez de la raíz. Hay que reescribirlas sumando un nivel. Están listadas en §2.3 (fila F2) y las comprueba la parte B del kill-test, que con `--simular-infra` da 13 de 13 `MAL`. Si se aplanara, la profundidad no cambiaría para `despliegue/*`, pero sí cambiarían todas las rutas internas | Se conserva la subcarpeta: `git mv X infra/X` para los cinco orígenes, y se reescriben las 13 líneas de F2 | Pablo / orquestador |
| **AMB-E2** | `bd/` es el proyecto Gradle `:bd`. `settings.gradle.kts:31-34` lo justifica así: «para que `./gradlew bd:reset` sea el mismo comando en las cinco máquinas». Hay dos caminos. (a) `include(":infra:bd")` cambia el nombre de las tareas, y hay 139 líneas que nombran `:bd` o `bd:<tarea>`. (b) Conservar `:bd` y reapuntar su directorio. `despliegue/Dockerfile:35` hace `COPY bd bd`. El mismo `settings.gradle.kts` se declara «el único archivo que nadie vuelve a editar», y #574 también lo edita | (b), conservar el nombre `:bd`. La API exacta para reapuntar el directorio **no se verificó**: se verifica contra la documentación de la versión de Gradle instalada en H2.S2.M2 (regla 00 §1.3) | Pablo |
| **AMB-E3** | Mover `sql/` rompe una convención documentada. `docs/Arquitectura/Estructura del repositorio.md` dibuja `sql/` y `despliegue/` en la raíz. `docs/Arquitectura/repository-boundaries.md` declara «`servicios/`, `plataforma/`, `bd/`, `sql/`, `seeders/`» del Backend. ADR-025 y ADR-032 fijan el mecanismo como `psql -f sql/aplicar.sql`. ¿Se actualizan esos documentos en el mismo PR? ¿Un ADR se edita o necesita un ADR nuevo que lo reemplace? | Actualizarlos en el mismo PR como docs vivos, sin ADR nuevo. **Sin confirmar** | Pablo |
| **AMB-E4** | `evidencia/` de la raíz es evidencia de trabajos cerrados. La regla 20 §1 manda la evidencia a `docs/trabajo/<trabajo>/evidencia/`. ¿El destino es `docs/evidencia/`, como propone el PLAN, o la carpeta de evidencia de cada trabajo de origen? Además, `apps/backoffice/e2e/caso-de-cumplimiento.e2e.ts` y `restaurar-sesion-visual.e2e.ts` **escriben** capturas en `../../evidencia/` (la raíz), y `despliegue/ensayos/arranque/lib.sh:16` escribe en `$RAIZ/evidencia/carril-D3`. Después de mover, esas rutas recrean `evidencia/` en la raíz | `docs/evidencia/`, según el PLAN. Las rutas de escritura se reescriben en H2.S2.M4 | Pablo / orquestador |
| **AMB-E5** | `carga/` (escenarios k6) es prueba de carga, no infraestructura. ¿Va a `infra/carga/`, como propone el PLAN, o a `herramientas/`? | `infra/carga/`, según el PLAN | Pablo |
| **AMB-E6** | Hay rutas que viven **fuera del repo** y no se pueden verificar con `git grep`. (1) El script del host se autoactualiza desde `/opt/aportaya/repo/despliegue/host/reconstruir-si-cambio.sh` (`despliegue/host/reconstruir-si-cambio.sh:38`) y se instala en `/opt/aportaya/bin/`. Si se mueve, la copia instalada busca la ruta vieja y deja de autoactualizarse. (2) La ruta del compose y el directorio base que tiene configurados Coolify. El VPS sigue la rama `test`. Hace falta un paso coordinado en el host, que es una acción sobre infraestructura compartida | No se toca el host. H2.S2 tiene que incluir la reinstalación en el host como paso explícito y confirmado | Pablo |

### 1.4 Dependencias con los PR abiertos

- **#574 (lote B, Kong)** borra `plataforma/gateway/**` (13 archivos) y agrega `despliegue/kong/**`
  (9 archivos), `postman/kong/` y ADR-060. También edita `settings.gradle.kts`, `.github/workflows/ci.yml`,
  `docker-compose.coolify.yml`, `despliegue/compose/base.yml`, `despliegue/host/reconstruir-si-cambio.sh`,
  `scripts/generar_compose.py`, `scripts/generar_gateway.py` y 5 archivos de `planes/`. Toca los
  mismos archivos que H2.S2, así que H2.S2 parte de dev **después** de mergear #574 y **se re-corre
  el script de M2**: los conteos de este mapa son de `f9d5a5977`, sin #574.
- **#588 a #591** tocan archivos que se mueven. #591: `despliegue/TEST.md`,
  `despliegue/ensayos/tipo_cambio_test.sh`, `seeders/dev/*`, `sql/61_dev/*` y `scripts/generar_semillas.py`.
  #590: `despliegue/TEST.md`, `docker-compose.coolify.yml` y `scripts/generar_compose.py`.
  #588 y #589 no tocan rutas de la raíz que se mueven. Mover antes de mergearlos genera conflictos de rename.
- Hay una ruta citada que **ya está rota hoy**: `entregables/secretos-ios.md`, en `ci.yml:621`, `:751` y `:812`, no
  existe en `entregables/`. Se anota y no se arregla (regla 00 §3.2).

## 2. Referencias por ruta (H2.S1.M2)

### 2.1 Cómo se contó

Comando exacto, desde la raíz del repo. La ronda 1 midió `f9d5a5977`; la ronda 2 midió el mismo árbol más el commit del veredicto, `60323a3c6`, que solo agrega `sesiones/veredictos/E.md`:

```bash
python3 docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H2.S1.M2-referencias.py          # conteos
python3 docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H2.S1.M2-referencias.py --lista  # + archivos
```

El script corre un `git grep -n -I -E '<regex>'` por patrón, sin pathspec (todo el árbol versionado, sin
binarios) y clasifica cada línea por la ruta del archivo. Gana el primer tipo que coincide:

| Tipo | Archivos |
|---|---|
| `trabajo-activo` | `docs/trabajo/2026-12-02-kong-capturas-microservicios/**` |
| `doc-historico` | `docs/trabajo/**` (otros trabajos) y `evidencia/**` de la raíz |
| `CI` | `.github/**` |
| `Gradle` | `settings.gradle.kts`, `build.gradle*`, `buildSrc/**`, `gradle/**`, `gradle.properties` |
| `compose-coolify-docker` | `docker-compose*`, `Dockerfile*`, `.dockerignore`, `despliegue/**` salvo los `.md` |
| `config-agentes` | `.claude/**`, `.agents/**`, `AGENTS.md`, `CLAUDE.md` |
| `script` | `scripts/**`, `*.sh`, `*.py`, `*.mjs`, `package.json`, `turbo.json` |
| `config-repo` | dotfiles de la raíz (`.gitignore`, `.gitleaksignore`, …) |
| `codigo` | `servicios/`, `plataforma/`, `apps/`, `packages/`, `clientes/`, `contratos/`, `landing/`, `herramientas/`, `postman/`, `bd/` (no `.md`) |
| `doc-vivo` | El resto: `.md` y texto fuera de `docs/trabajo`, incluidos `planes/` y `entregables/` |

El prefijo `(^|[^/[:alnum:]_.-])` exige que la ruta empiece en la raíz: `servicios/x/src/main/resources/sql/`
o `docs/trabajo/y/evidencia/` no cuentan, igual que el kill-test de H2.S2.M4. Como ese prefijo
deja afuera las rutas armadas de otra forma, se agregaron **ocho patrones transversales**:
nombre suelto (`RAIZ / "sql"`, `resolve("sql")` y, desde la ronda 2, `Path.of("seeders")` y `Paths.get(`), ruta desde una variable (`$RAIZ/evidencia`, `$REPO/sql`),
ruta relativa `../../sql/`, ruta anclada `/sql/` (CODEOWNERS), `COPY bd bd`, nombre en línea
propia (`.dockerignore`) y, en la ronda 2:

- **`cd`/`working-directory`/`-f` con nombre suelto** (F1): `cd sql && psql … -f aplicar.sql`. Regex
  `(cd|pushd|working-directory:|-f|--file|-C)[[:space:]]+["']?(\./)?<carpeta>([[:space:]"'&;)]|$)`.
- **Raíz por profundidad dentro de una carpeta que se mueve** (F2): `(\.\./\.\.|parent\.parent|parents\[[0-9]\])`
  con pathspec `despliegue bd sql seeders carga tools ':!*.md'`. No nombra la carpeta: se rompe porque
  cambia la profundidad.

Desde la ronda 2, el script excluye del conteo los archivos del propio lote E (`mapa-carpetas.md`,
`evidencia/H2.S1.M*`, `evidencia/H2.S2.M4*`, `sesiones/entregas/E.md` y `sesiones/veredictos/E.md`), porque
citan las rutas que miden.

«Fuera de comentario» es una heurística: cuenta las líneas de archivos que no son `.md` ni docs y que no
empiezan con `//`, `#`, `*`, `/*`, `<!--`, `--` o `;`. Son las que, con alta probabilidad, **se rompen**
si no se reescriben. Las demás citan la ruta en prosa, como `planes/01 §0.7` en un Javadoc.

### 2.2 Conteo por ruta y por tipo (líneas)

| Ruta | Total | Archivos | CI | Gradle | compose / Docker | script | código | config-repo | config-agentes | doc vivo | trabajo activo | doc histórico | **Fuera de comentario** |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| `planes/` | 840 | 373 | 1 | 3 | 0 | 29 | 110 | 0 | 34 | 237 | 32 | 394 | **28** (código 4, script 24) |
| `entregables/` | 90 | 43 | 3 | 0 | 0 | 1 | 22 | 0 | 0 | 33 | 1 | 30 | **3** (CI 1, código 2) |
| `evidencia/` de la raíz, por nombre | 61 | 16 | 0 | 0 | 4 | 1 | 0 | 0 | 0 | 32 | 13 | 11 | **4** (compose 3, script 1) |
| `PROGRESO.md` | 16 | 9 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 6 | 1 | 9 | **0** |
| `PENDIENTES.md` | 14 | 12 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 1 | 13 | **0** |
| `despliegue/` | 1320 | 413 | 3 | 1 | 95 | 29 | 24 | 3 | 6 | 147 | 98 | 914 | **70** (CI 2, Gradle 1, código 6, compose 33, config-repo 3, script 25) |
| `bd/` | 16 | 14 | 0 | 1 | 0 | 0 | 0 | 0 | 0 | 8 | 1 | 6 | **0** |
| `:bd` / `bd:<tarea>` (Gradle) | 139 | 52 | 0 | 4 | 1 | 7 | 0 | 0 | 4 | 32 | 2 | 89 | **8** (Gradle 1, script 7) |
| `sql/` | 8164 | 871 | 20 | 29 | 26 | 52 | 87 | 0 | 84 | 772 | 55 | 7039 | **117** (CI 20, Gradle 8, código 35, compose 9, script 45) |
| `seeders/` | 463 | 247 | 1 | 2 | 16 | 16 | 29 | 0 | 34 | 192 | 15 | 158 | **25** (CI 1, Gradle 2, código 10, script 12) |
| `carga/` | 67 | 44 | 0 | 0 | 0 | 0 | 1 | 0 | 24 | 21 | 1 | 20 | **0** |
| `tools/` | 30 | 6 | 0 | 0 | 0 | 0 | 0 | 0 | 4 | 0 | 2 | 24 | **0** |
| Nombre suelto (`RAIZ / "sql"`, `resolve("sql")`, `Path.of(`) | 28 | 18 | 0 | 0 | 1 | 18 | 7 | 0 | 0 | 1 | 0 | 1 | **26** |
| Desde una variable (`$RAIZ/…`, `$REPO/…`) | 35 | 18 | 0 | 0 | 16 | 3 | 0 | 0 | 2 | 3 | 1 | 10 | **19** |
| Relativa `../` | 76 | 27 | 0 | 0 | 0 | 0 | 7 | 0 | 0 | 42 | 10 | 17 | **7** |
| Anclada `/x/` | 38 | 17 | 2 | 0 | 4 | 1 | 3 | 0 | 6 | 2 | 0 | 20 | **10** |
| `COPY`/`ADD` con nombre suelto | 15 | 14 | 0 | 0 | 2 | 0 | 0 | 0 | 0 | 0 | 0 | 13 | **2** |
| Nombre en línea propia | 6 | 5 | 0 | 0 | 2 | 0 | 0 | 0 | 2 | 2 | 0 | 0 | **2** |
| `cd`/`working-directory`/`-f` con nombre suelto (F1, ronda 2) | 15 | 9 | 5 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 5 | 5 | **5** (CI 5) |
| Raíz por profundidad dentro de una carpeta que se mueve (F2, ronda 2) | 13 | 12 | 0 | 0 | 13 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | **13** (compose 13) |
| **Total** | **11 446** | — | **35** | **40** | **180** | **157** | **290** | **3** | **200** | **1530** | **238** | **8773** | **339** |

- **Históricos contra vivos.** De las 11 446 líneas, 8 773 son de docs históricos (`docs/trabajo/*`
  y `evidencia/` de la raíz, 76,6 %). Esos **no se reescriben**: el kill-test de H2.S2.M4 los excluye.
  Quedan 2 673 líneas en archivos vivos: 238 del trabajo activo, 1 530 de docs vivos, 200 de config de
  agentes y 705 de CI, Gradle, compose, scripts, código y config-repo. De estas 705, **339 están fuera
  de comentario**. En la ronda 1 eran 11 417 y 320: la diferencia son F1 (+5), F2 (+13) y `Path.of(` (+1).
- **Solapamiento.** Los patrones casi no se solapan, porque el prefijo excluye `/` y los patrones
  transversales cubren justo esos casos. Aun así, la suma es una cota superior, no un conteo de
  líneas únicas.
- **`evidencia/` amplio** (`(^|[^/…])evidencia/`) da **3 661 líneas / 528 archivos** y **no entra en el
  total**. Casi todas citan la carpeta `evidencia/` de un trabajo, no la de la raíz. La fila «por nombre»
  usa los 28 nombres de primer nivel de `evidencia/` de la raíz (`git ls-tree HEAD evidencia/`).
- **Falsos positivos conocidos.** «Anclada» incluye rutas **dentro de un contenedor** que no se
  reescriben: `/sql/aplicar.sql` en `despliegue/aplicar-esquema.sh` y `scripts/generar_k8s.py:400`.
  También incluye `/carga` de un JSON Pointer (`ConsumidorDeCambiosDeAccesoTest.java`). «Relativa `../`» incluye
  `../evidencia/` relativo a `docs/auditoria-produccion/`. «Nombre suelto» incluye `"sql"` y `"carga"`
  como claves de JSON y de mapas. `planes/` y `entregables/` en `codigo` son casi todos comentarios
  que citan el plan.

### 2.3 Referencias que rompen algo si no se reescriben (lectura manual de las 339)

| Ruta | Dónde | Qué rompe |
|---|---|---|
| `sql/` | `plataforma/comun-pruebas/.../BaseDePrueba.java:87` (bind `repositorio.resolve("sql")`) y `:125` (**`raizDelRepositorio()` detecta la raíz buscando el directorio `sql/`**) | Toda prueba de integración con Testcontainers: sin `sql/` en la raíz, la búsqueda sube hasta `/` y lanza `IllegalStateException` |
| `sql/` | `.github/workflows/ci.yml` (139, 157, 233 a 264) y `boveda-y-esquema.yml` (84 a 144) | El paso de deriva `git diff --exit-code -- sql/` y la aplicación del esquema en CI |
| `sql/`, `seeders/`, `despliegue/` | `bd/build.gradle.kts:8,36,40,45-47` | Las tareas `bd:*` (`aplicar`, `semillas`, `dev`, `verificaciones`) y el compose base |
| `sql/`, `bd`, `despliegue/` | `despliegue/Dockerfile:35,41,42` y `Dockerfile.esquema:19,20` | La construcción de las imágenes de servicio y de la imagen del esquema |
| `sql/`, `seeders/`, `planes/`, `despliegue/` | `scripts/generar_ddl.py:51` (`OUT = Path("sql")`), `generar_semillas.py:82`, `catalogo_de_datos.py:277`, `generar_volumen_dev.py:47`, `inyectar_metadata.py:327,332`, `verificar_seguridad.py:55,186,203,414,444`, `generar_k8s.py:48,50`, `verificar_carriles.py:39-41`, `verificar_maqueta.py:31`, `verificar_boveda.py:287` y `generar_compose.py` | Los generadores escriben en la ruta vieja, y la deriva de CI lo detecta como desfase |
| `despliegue/`, `evidencia/` | `despliegue/ensayos/**/*.sh` (`$RAIZ/despliegue/…`, `$REPO/sql`, `$RAIZ/evidencia/carril-D3`) y `scripts/entrega_simulada.sh:21,90,91` | Los ensayos de arranque, alarmas, restauración e integración |
| `/sql/`, `/despliegue/` | `.github/CODEOWNERS:31,43` | Los dueños de las rutas que se mueven quedan sin efecto |
| `despliegue/…` | `.gitignore:52,56,71` | Los artefactos generados (`k8s/generado`, `compose/servicios.yml`, `base.local.yml`) dejan de estar ignorados |
| `planes`, `seeders` | `.dockerignore:8,10` | Vuelven a entrar al contexto de Docker (no rompe, pero engorda la imagen y va contra ADR-025) |
| `sql/`, `evidencia/` | `apps/backoffice/src/app/nucleo/matriz-de-roles*.spec.ts` (`../../sql/60_semillas/…`) y `apps/backoffice/e2e/*.e2e.ts` (`../../evidencia/`) | Las pruebas del backoffice que leen el catálogo de roles, y las capturas que recrean `evidencia/` en la raíz |
| `despliegue/host/…` | `despliegue/host/reconstruir-si-cambio.sh:38` (`/opt/aportaya/repo/despliegue/host/…`) | La autoactualización del script del host. Ver AMB-E6 |
| **F1** `sql` sin barra | `.github/workflows/ci.yml:114`, `:235`, `:846`, `:916` y `:1031` (`cd sql && psql … -f aplicar.sql`) | La aplicación del esquema en los cuatro jobs de CI que levantan PostgreSQL. Ningún patrón con barra la ve |
| **F2** raíz por profundidad | `despliegue/compose/base.yml:56` (`../..:/repo:ro`) y `:266` (`context: ../..`); `alertas/evaluar_alarmas.py:35`; `diagnosticos/definer_estatico.py:13`; `diagnosticos/diagnostico_definer.sh:9`; `ensayos/alarmas/ensayo_alarmas.sh:15`; `ensayos/arranque/lib.sh:13`; `ensayos/barrido_de_logs.py:62`; `ensayos/ciclo_central_stack.sh:23`; `ensayos/integracion/correr.sh:15`; `ensayos/restauracion/ensayo_restauracion.sh:18`; `ensayos/rotacion/ensayo_rotacion.py:45`; `host/crear-topicos.sh:21` (13 líneas, 12 archivos, todos en `despliegue/`) | Con `infra/despliegue/` (AMB-E1), `RAIZ`/`REPO` resuelve a `infra/`. Rompe los ensayos, `crear-topicos.sh` del host, el `context:` de build y el volumen `/repo` del compose base |
| **NB1** raíz por carpeta | `BaseDePrueba.java:125` (`sql`), `servicios/identidad/.../SegregacionDeFuncionesTest.java:152` (`seeders`; además `:29` `Path.of("seeders", …)`), `servicios/nucleo-financiero/.../LibroBenchmarkTest.java:231` (`sql`) y `servicios/transparencia/.../EtapaCatalogoRepositorioTest.java:96` (`sql`) | **Rotura.** Los cuatro tests encuentran la raíz del repo subiendo hasta un directorio que tenga `sql/` o `seeders/`. Sin esas carpetas en la raíz, suben hasta `/` y fallan |
| **NB2** `evidencia/` | `.github/workflows/ci.yml:433` (`path: evidencia/**/*.png` del artifact `f6b`) | No rompe el build: el patrón queda obsoleto y deja de subir lo que se escriba en `docs/evidencia/` |
| **NB3** `planes` | `scripts/verificar_seguridad.py:88` (`EXCLUIDOS = {…, "planes", …}`) | La exclusión por nombre deja de apuntar a algo. `docs` ya está excluido, así que no cambia el resultado, pero queda código muerto |

### 2.5 Kill-test ampliado de H2.S2.M4 (ronda 3)

El kill-test del PLAN (`grep -rnE '(^|[^/])(despliegue|seeders|planes|entregables)/'`) no ve F1, F2,
`resolve("sql")`, `COPY bd bd`, `COPY sql /sql`, CODEOWNERS ni `$RAIZ/`. El reemplazo es
[`evidencia/H2.S2.M4-kill-test.py`](../evidencia/H2.S2.M4-kill-test.py):

```bash
python3 docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H2.S2.M4-kill-test.py --autotest       # testigos sintéticos
python3 docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H2.S2.M4-kill-test.py                  # hoy: exit 1
python3 docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H2.S2.M4-kill-test.py --simular-infra  # parte B tras mover
```

- **Parte A.** Une los patrones de §2.1 que nombran una carpeta y cuenta líneas únicas. Excluye los docs
  históricos (`docs/trabajo/`, `evidencia/`, `docs/evidencia/`) y el trabajo activo.
  - El patrón de directorio de trabajo cubre `cd`, `pushd`, `working-directory:`, `working_dir:`, `workdir`,
    `context:`, `cwd:`, `chdir(`, `-f`, `--file`, `-C`, `--project-dir` y `--directory`, con `./` opcional y
    también con `=`. Lo de `context:`, `cwd:` y los flags largos se sumó en la ronda 3.
  - **Ronda 3:** en un `COPY`/`ADD` solo se descarta el **último** argumento, que es el destino dentro de la
    imagen. Los orígenes se evalúan como rutas del repo. Así `despliegue/Dockerfile.esquema:19` (`COPY sql /sql`)
    vuelve a contar como referencia viva; en la ronda 2 era un falso negativo.
  - Una línea se descarta como «solo contenedor» únicamente si, quitados el destino del `COPY` y los fragmentos
    de contenedor (`-f /sql/…`, `"/sql/aplicar`, `:/repo/sql`, `"/carga`), ya no queda ninguna ruta del repo.
- **Parte B.** Busca toda línea que sube niveles (`..`, `.parent`/`parents[k]` con `__file__`) dentro de una
  carpeta que se mueve o de su destino. Deja afuera `.md`, `.sql`, `.json` y los comentarios. La línea se clasifica
  según dónde aterriza desde el directorio del archivo:
  - `INT` si queda dentro de su carpeta tope, porque se mueve con ella;
  - `OK` si llega a la raíz;
  - `MAL` en cualquier otro caso.

  Ahora ve también el ascenso de **un solo nivel**: `$(dirname "$0")/..` en `bd/`, `carga/` o `tools/`.
  Hoy da 20 líneas: 13 `OK` (las de F2) y 7 `INT` (`../observabilidad`, `../nginx` y `.parent / "reglas.yml"`).
- **Testigos reales (9).** F1; F2 en `compose/base.yml` y en `host/crear-topicos.sh`; `resolve("sql")`;
  `Path.of("seeders")`; `COPY bd bd`; **`COPY sql /sql`** (agregado en la ronda 3); CODEOWNERS `/sql/`; `$RAIZ/evidencia`.
- **Testigos sintéticos (`--autotest`, 16 casos).** Se arman en un repo git temporal y no tocan este repo.
  - Casos que tiene que ver: `COPY sql /sql`, `context: ./sql`, `cwd: seeders`, `--project-dir carga`,
    `cd sql &&`, `working-directory: seeders` y `$REPO/sql` en una línea con `:/repo/sql`.
  - Casos que no tiene que contar: `psql -f /sql/` (contenedor), `working_dir: /app` y `servicios/x/…/sql/`.
  - Parte B: `$(dirname "$0")/..` en `bd/`, que hoy da `OK` y simulando `infra/` da `MAL`; `../..` en `bd/`, que da
    `MAL`; `__file__.parent.parent` en `tools/`, que da `OK`; y `../observabilidad`, que da `INT` en los dos modos.
- **Resultado de hoy:** autotest `16/16 PASS`. El kill-test da
  `RESULTADO: parteA=2654 parteB_mal=0 testigos_ciegos=0` y exit 1, como corresponde antes de mover. Con
  `--simular-infra` da `parteB_mal=13`. Salida literal en
  [`evidencia/H2.S2.M4-kill-test.txt`](../evidencia/H2.S2.M4-kill-test.txt).
- **Criterio de H2.S2.M4:** exit 0 (parte A = 0 y ningún `MAL`) y `--autotest` en verde.
- **Límites declarados.** La parte A también cuenta la prosa de docs vivos. Con el criterio del PLAN, H2.S2 la
  reescribe o declara la excepción. En la parte B, la base de un `..` es el directorio del archivo, como pasa
  en las 20 líneas de hoy. Si aparece una línea nueva con otra base, hay que revisarla a mano.

### 2.4 Archivos por ruta (sin docs; los docs están en `evidencia/H2.S1.M2-lista.txt`)

Formato: `archivo` (líneas). Incluye las líneas de comentario. Los `doc-historico` solo se cuentan.

**planes/**

- CI (1 archivos): `.github/workflows/ci.yml` (1)
- Gradle (3 archivos): `build.gradle.kts` (1), `buildSrc/src/main/kotlin/aportaya.base.gradle.kts` (1), `gradle/libs.versions.toml` (1)
- codigo (101 archivos): `apps/backoffice/playwright.config.ts` (1), `apps/backoffice/src/app/nucleo/secciones.ts` (1), `apps/backoffice/src/app/rutas/contabilidad/periodo/pantalla-de-periodo.spec.ts` (1), `apps/backoffice/src/app/rutas/cumplimiento/dominio/cu97-alertas.ts` (1), `apps/backoffice/src/app/rutas/publicidad/dominio/cu113-cu114-consumo.ts` (1), `apps/backoffice/src/app/rutas/sistemas/operaciones/dominio/operaciones.json` (1), `apps/backoffice/src/app/rutas/sistemas/sistemas.routes.ts` (1), `apps/movil/analysis_options.yaml` (1), `apps/movil/integration_test/doble_envio_test.dart` (1), `apps/movil/integration_test/sin_conexion_test.dart` (1), `apps/movil/lib/dominio/puertos/biometria.dart` (1), `apps/movil/lib/dominio/verificacion_contrato.dart` (1), `apps/movil/lib/main.dart` (1), `apps/movil/lib/pantallas/billetera/textos.dart` (1), `apps/movil/lib/pantallas/identidad/pantalla_verificacion_profunda.dart` (1), `apps/movil/lib/pantallas/pasanaku/dominio/cu20_crear_grupo.dart` (1), `apps/movil/lib/pantallas/pasanaku/pantalla_mi_estado.dart` (1), `apps/movil/lib/pantallas/pasanaku/pantalla_reclamo_pendiente.dart` (1), `apps/movil/lib/pantallas/pasanaku/rutas.dart` (1), `apps/movil/pubspec.yaml` (2), `apps/movil/test/widget/deep_link_test.dart` (1), `apps/web/lighthouserc.cjs` (1), `apps/web/pruebas/e2e/web-verificacion.e2e.ts` (2), `apps/web/src/app/app.routes.server.ts` (2), `apps/web/src/app/app.routes.ts` (1), `apps/web/src/app/paginas/contrato-de-adhesion/contrato-de-adhesion.ts` (1), `apps/web/src/app/paginas/tarifas/tarifas.ts` (3), `apps/web/src/app/paginas/verificar/verificar.ts` (1), `apps/web/src/app/rutas-de-servidor.spec.ts` (1), `apps/web/src/app/seo/json-ld.ts` (1), `apps/web/src/app/seo/servicio-meta.ts` (1), `apps/web/src/app/verificadores/verificador-de-sorteo.ts` (1), `packages/diseno_flutter/analysis_options.yaml` (1), `packages/dominio-cliente/package.json` (1), `packages/dominio-cliente/src/cadena.ts` (1), `packages/simulado/src/muestra.ts` (1), `packages/tokens/dinero/formatear.ts` (1), `packages/ui/src/public-api.ts` (1), `plataforma/comun-mensajeria/src/test/java/bo/aportaya/plataforma/mensajeria/BarridoTest.java` (1), `plataforma/comun-web/src/main/java/bo/aportaya/plataforma/web/seguridad/SesionDeLaPeticion.java` (1), `plataforma/comun-web/src/test/java/bo/aportaya/plataforma/web/BarridoTest.java` (1), `servicios/aportes/src/main/java/bo/aportaya/aportes/Aplicacion.java` (1), `servicios/aportes/src/main/java/bo/aportaya/aportes/aplicacion/CU99EnrutarProveedor.java` (1), `servicios/aportes/src/main/java/bo/aportaya/aportes/dominio/MotivoDeReembolso.java` (1), `servicios/aportes/src/main/resources/openapi/aportes.yaml` (3), `servicios/aportes/src/test/java/bo/aportaya/aportes/BarridoTest.java` (1), `servicios/auditoria/src/main/java/bo/aportaya/auditoria/Aplicacion.java` (1), `servicios/auditoria/src/main/resources/catalogo/catalogo-operaciones.json` (1), `servicios/auditoria/src/test/java/bo/aportaya/auditoria/BarridoTest.java` (1), `servicios/cumplimiento/src/main/java/bo/aportaya/cumplimiento/Aplicacion.java` (1), `servicios/cumplimiento/src/main/resources/openapi/cumplimiento.yaml` (1), `servicios/cumplimiento/src/test/java/bo/aportaya/cumplimiento/BarridoTest.java` (1), `servicios/entregas/src/main/java/bo/aportaya/entregas/Aplicacion.java` (1), `servicios/entregas/src/test/java/bo/aportaya/entregas/BarridoTest.java` (1), `servicios/erp/src/main/java/bo/aportaya/erp/Aplicacion.java` (1), `servicios/erp/src/main/java/bo/aportaya/erp/aplicacion/CU100AbrirCerrarPeriodo.java` (1), `servicios/erp/src/main/java/bo/aportaya/erp/aplicacion/CU103FacturaDeProveedor.java` (1), `servicios/erp/src/main/resources/openapi/erp.yaml` (1), `servicios/erp/src/test/java/bo/aportaya/erp/BarridoTest.java` (1), `servicios/garantia/src/main/java/bo/aportaya/garantia/Aplicacion.java` (1), `servicios/garantia/src/test/java/bo/aportaya/garantia/BarridoTest.java` (1), `servicios/garantia/src/test/java/bo/aportaya/garantia/CU25Test.java` (1), `servicios/grupos/src/main/java/bo/aportaya/grupos/Aplicacion.java` (1), `servicios/grupos/src/test/java/bo/aportaya/grupos/ArranqueTest.java` (1), `servicios/grupos/src/test/java/bo/aportaya/grupos/BarridoTest.java` (1), `servicios/identidad/src/main/java/bo/aportaya/identidad/Aplicacion.java` (1), `servicios/identidad/src/main/resources/openapi/identidad.yaml` (1), `servicios/identidad/src/test/java/bo/aportaya/identidad/BarridoTest.java` (1), `servicios/inversiones/src/main/java/bo/aportaya/inversiones/Aplicacion.java` (1), `servicios/inversiones/src/test/java/bo/aportaya/inversiones/BarridoTest.java` (1), `servicios/notificaciones/src/main/java/bo/aportaya/notificaciones/Aplicacion.java` (1), `servicios/notificaciones/src/main/resources/openapi/notificaciones.yaml` (1), `servicios/notificaciones/src/test/java/bo/aportaya/notificaciones/BarridoTest.java` (1), `servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/Aplicacion.java` (1), `servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/aplicacion/CU40EvaluarLimites.java` (1), `servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/aplicacion/CU51EjecutarCierreDiario.java` (1), `servicios/nucleo-financiero/src/main/resources/openapi/nucleo-financiero.yaml` (2), `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/BarridoTest.java` (1), `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU51Test.java` (1), `servicios/organizador/src/main/java/bo/aportaya/organizador/Aplicacion.java` (1), `servicios/organizador/src/main/java/bo/aportaya/organizador/aplicacion/CU93SancionarOrganizador.java` (1), `servicios/organizador/src/test/java/bo/aportaya/organizador/BarridoTest.java` (1), `servicios/organizador/src/test/java/bo/aportaya/organizador/CU90Test.java` (1), `servicios/organizador/src/test/java/bo/aportaya/organizador/CU92Test.java` (1), `servicios/organizador/src/test/java/bo/aportaya/organizador/CU93Test.java` (1), `servicios/organizador/src/test/java/bo/aportaya/organizador/CU95Test.java` (2), `servicios/organizador/src/test/java/bo/aportaya/organizador/CU96Test.java` (1), `servicios/publicidad/src/main/java/bo/aportaya/publicidad/Aplicacion.java` (1), `servicios/publicidad/src/main/resources/openapi/publicidad.yaml` (1), `servicios/publicidad/src/test/java/bo/aportaya/publicidad/BarridoTest.java` (1), `servicios/tarifas/src/main/java/bo/aportaya/tarifas/Aplicacion.java` (1), `servicios/tarifas/src/main/java/bo/aportaya/tarifas/aplicacion/CU30CotizarComision.java` (1), `servicios/tarifas/src/main/java/bo/aportaya/tarifas/dominio/EstadoDelDevengo.java` (1), `servicios/tarifas/src/main/resources/openapi/tarifas.yaml` (1), `servicios/tarifas/src/test/java/bo/aportaya/tarifas/BarridoTest.java` (1), `servicios/tarifas/src/test/java/bo/aportaya/tarifas/CU32RechazosTest.java` (1), `servicios/tarifas/src/test/java/bo/aportaya/tarifas/CU34RechazosTest.java` (1), `servicios/transparencia/src/main/java/bo/aportaya/transparencia/Aplicacion.java` (1), `servicios/transparencia/src/main/java/bo/aportaya/transparencia/dominio/CadenaDeBloques.java` (1), `servicios/transparencia/src/main/resources/openapi/transparencia.yaml` (1), `servicios/transparencia/src/test/java/bo/aportaya/transparencia/BarridoTest.java` (1)
- script (6 archivos): `packages/simulado/scripts/inyectar-ejemplos.mjs` (1), `scripts/auditar_backend.py` (1), `scripts/nuevo_servicio.py` (2), `scripts/verificar_carriles.py` (10), `scripts/verificar_frontend.py` (1), `scripts/verificar_maqueta.py` (14)

**entregables/**

- CI (1 archivos): `.github/workflows/ci.yml` (3)
- codigo (18 archivos): `apps/backoffice/e2e/config-invalida.e2e.ts` (2), `apps/backoffice/src/app/nucleo/gateway.ts` (2), `apps/backoffice/src/app/nucleo/refresco-de-sesion.ts` (1), `apps/backoffice/src/app/nucleo/registro-de-acceso.interceptor.ts` (1), `apps/backoffice/src/app/rutas/contabilidad/cobros/ficha-de-cobro.spec.ts` (1), `apps/backoffice/src/app/rutas/sistemas/dominio/puertos.ts` (2), `apps/backoffice/src/tipos/clientes-angular.doble.d.ts` (1), `apps/movil/ios/ExportOptions.plist` (1), `apps/movil/lib/dominio/cliente.dart` (1), `apps/movil/lib/dominio/configuracion.dart` (1), `apps/movil/lib/infraestructura/capacidades.dart` (1), `apps/movil/lib/infraestructura/ios/biometria_ios.dart` (1), `apps/movil/lib/infraestructura/plataforma.dart` (1), `apps/web/src/app/nucleo/gateway.ts` (1), `packages/simulado/src/backoffice-sistemas/tipos.ts` (1), `packages/ui/src/dialogo/dialogo.spec.ts` (1), `packages/ui/src/dialogo/politica-de-descarte.ts` (1), `packages/ui/src/estado-de-pantalla/estado-de-pantalla.exhaustividad.spec.ts` (2)
- script (1 archivos): `scripts/humo.mjs` (1)

**evidencia/ (raíz, por nombre)**

- compose-coolify-docker (2 archivos): `despliegue/aplicar-esquema.sh` (1), `despliegue/ensayos/arranque_completo.sh` (3)
- script (1 archivos): `scripts/generar_compose.py` (1)

**despliegue/**

- CI (1 archivos): `.github/workflows/ci.yml` (3)
- Gradle (1 archivos): `bd/build.gradle.kts` (1)
- codigo (18 archivos): `apps/backoffice/e2e/aceptacion/apoyo/siembra-real.ts` (4), `apps/backoffice/src/app/rutas/sistemas/dominio/base-de-datos.ts` (1), `plataforma/comun-mensajeria/src/main/java/bo/aportaya/plataforma/mensajeria/VerificadorDeColasMuertas.java` (2), `plataforma/comun-pruebas/src/test/java/bo/aportaya/plataforma/pruebas/seguridad/AlarmasContratoTest.java` (3), `plataforma/comun-pruebas/src/test/java/bo/aportaya/plataforma/pruebas/seguridad/RotacionDeSecretosContratoTest.java` (1), `plataforma/gateway/src/main/resources/application-staging.yml` (1), `plataforma/gateway/src/main/resources/application.yml` (1), `plataforma/gateway/src/test/java/bo/aportaya/gateway/ArranqueRateLimitGatewayTest.java` (1), `servicios/entregas/src/test/java/bo/aportaya/entregas/infraestructura/TitularPorHttpTest.java` (1), `servicios/garantia/src/test/java/bo/aportaya/garantia/CU27ReclamoEnCursoTest.java` (1), `servicios/garantia/src/test/java/bo/aportaya/garantia/infraestructura/EfectoDeReclamosPorHttpTest.java` (1), `servicios/grupos/src/test/java/bo/aportaya/grupos/CUCesionDeDerechoTest.java` (1), `servicios/identidad/src/test/java/bo/aportaya/identidad/RotacionDeClavesDeFirmaTest.java` (1), `servicios/notificaciones/src/test/java/bo/aportaya/notificaciones/web/AlarmasOperativasWebTest.java` (1), `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU24EntregasEventosTest.java` (1), `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CUConsumoDeAportesTest.java` (1), `servicios/organizador/src/test/java/bo/aportaya/organizador/CU93ReclamoEnCursoTest.java` (1), `servicios/organizador/src/test/java/bo/aportaya/organizador/infraestructura/EfectoDeReclamosPorHttpTest.java` (1)
- compose-coolify-docker (40 archivos): `apps/backoffice/docker/Dockerfile.backoffice` (1), `apps/movil/docker/Dockerfile.movil-web` (1), `apps/web/docker/Dockerfile.web` (1), `despliegue/Dockerfile` (2), `despliegue/Dockerfile.esquema` (2), `despliegue/alertas/evaluar_alarmas.py` (3), `despliegue/alertas/reglas.yml` (2), `despliegue/compose/base.yml` (3), `despliegue/compose/init/00-arranque.sql` (1), `despliegue/diagnosticos/definer_estatico.py` (1), `despliegue/diagnosticos/diagnostico_definer.sh` (1), `despliegue/ensayos/alarmas/ensayo_alarmas.sh` (2), `despliegue/ensayos/aprovisionar_cuentas_servicio_test.sh` (3), `despliegue/ensayos/arrancar_totp_test.sh` (3), `despliegue/ensayos/arranque/construir_imagenes.sh` (7), `despliegue/ensayos/arranque/infra.yml` (1), `despliegue/ensayos/arranque/lib.sh` (3), `despliegue/ensayos/arranque/sembrar_usuarios.sh` (1), `despliegue/ensayos/arranque/servicios.override.yml` (1), `despliegue/ensayos/arranque_completo.sh` (5), `despliegue/ensayos/bajar_entorno.sh` (3), `despliegue/ensayos/barrido_de_logs.py` (1), `despliegue/ensayos/ciclo_central_stack.sh` (11), `despliegue/ensayos/integracion/carril_i.py` (1), `despliegue/ensayos/integracion/correr.sh` (3), `despliegue/ensayos/integracion/h14.py` (1), `despliegue/ensayos/integracion/lib.py` (1), `despliegue/ensayos/integracion/recorridos.py` (2), `despliegue/ensayos/integracion/sembrar_aceptacion.py` (1), `despliegue/ensayos/politica_invitacion_test.sh` (2), `despliegue/ensayos/proveedor_qr_test.sh` (3), `despliegue/ensayos/restauracion/ensayo_restauracion.sh` (1), `despliegue/ensayos/rotacion/ensayo_rotacion.py` (1), `despliegue/ensayos/sandbox_licencia_test.sh` (4), `despliegue/ensayos/sembrar_test.sh` (4), `despliegue/host/crear-topicos.sh` (2), `despliegue/host/reconstruir-si-cambio.sh` (7), `despliegue/observabilidad/compose.yml` (1), `despliegue/observabilidad/otel-collector.yml` (1), `docker-compose.coolify.yml` (1)
- config-repo (1 archivos): `.gitignore` (3)
- script (11 archivos): `scripts/auditar_backend.py` (1), `scripts/auditoria/detectar_cambios.py` (1), `scripts/auditoria/verificar_limites_compose.py` (3), `scripts/ciclo_central_recorrido.py` (1), `scripts/clave_dev.py` (1), `scripts/generar_compose.py` (7), `scripts/generar_ddl.py` (1), `scripts/generar_k8s.py` (3), `scripts/generar_semillas.py` (7), `scripts/listar_topicos.py` (3), `scripts/probar_humo.py` (1)

**bd/**

- Gradle (1 archivos): `settings.gradle.kts` (1)

**bd (proyecto Gradle :bd / bd:tarea)**

- Gradle (2 archivos): `bd/build.gradle.kts` (2), `settings.gradle.kts` (2)
- compose-coolify-docker (1 archivos): `despliegue/compose/base.yml` (1)
- script (3 archivos): `scripts/generar_semillas.py` (3), `scripts/idempotencia.py` (2), `scripts/probar_humo.py` (2)

**sql/**

- CI (2 archivos): `.github/workflows/boveda-y-esquema.yml` (9), `.github/workflows/ci.yml` (11)
- Gradle (20 archivos): `bd/build.gradle.kts` (6), `build.gradle.kts` (1), `buildSrc/src/main/kotlin/aportaya.base.gradle.kts` (2), `buildSrc/src/main/kotlin/aportaya.servicio.gradle.kts` (1), `plataforma/comun-web/build.gradle.kts` (4), `servicios/aportes/build.gradle.kts` (1), `servicios/auditoria/build.gradle.kts` (1), `servicios/cumplimiento/build.gradle.kts` (1), `servicios/entregas/build.gradle.kts` (1), `servicios/erp/build.gradle.kts` (1), `servicios/garantia/build.gradle.kts` (1), `servicios/grupos/build.gradle.kts` (1), `servicios/identidad/build.gradle.kts` (1), `servicios/inversiones/build.gradle.kts` (1), `servicios/notificaciones/build.gradle.kts` (1), `servicios/nucleo-financiero/build.gradle.kts` (1), `servicios/organizador/build.gradle.kts` (1), `servicios/publicidad/build.gradle.kts` (1), `servicios/tarifas/build.gradle.kts` (1), `servicios/transparencia/build.gradle.kts` (1)
- codigo (57 archivos): `apps/backoffice/e2e/aceptacion/apoyo/doble-con-estado.ts` (1), `apps/backoffice/e2e/f2-posiciones-y-roles.e2e.ts` (2), `apps/backoffice/src/app/nucleo/catalogo-de-roles.pruebas.ts` (1), `apps/backoffice/src/app/nucleo/matriz-de-roles.spec.ts` (1), `apps/backoffice/src/app/nucleo/secciones.ts` (1), `apps/backoffice/src/app/rutas/grupos/dominio/consulta-de-grupos.ts` (1), `apps/backoffice/src/app/rutas/sistemas/dominio/base-de-datos.ts` (1), `apps/backoffice/src/app/rutas/sistemas/guardia-rol-sistemas.ts` (1), `apps/movil/lib/pantallas/billetera/textos.dart` (1), `apps/movil/lib/pantallas/identidad/pasos_alta/catalogo_del_perfil.dart` (1), `apps/movil/lib/pantallas/pasanaku/textos_del_orden_de_cobro.dart` (1), `apps/movil/lib/pantallas/reputacion/textos_de_etapas.dart` (1), `apps/web/src/app/paginas/inicio/secciones/cierre.ts` (2), `plataforma/comun-mensajeria/src/main/java/bo/aportaya/plataforma/mensajeria/ConfiguracionMensajeria.java` (1), `plataforma/comun-pruebas/src/main/java/bo/aportaya/plataforma/pruebas/BaseDePrueba.java` (3), `plataforma/comun-pruebas/src/test/java/bo/aportaya/plataforma/pruebas/seguridad/AlarmasContratoTest.java` (2), `plataforma/comun-pruebas/src/test/java/bo/aportaya/plataforma/pruebas/seguridad/PoliticaDeAcceso.java` (1), `plataforma/comun-web/src/main/java/bo/aportaya/plataforma/web/CatalogoDeErrores.java` (1), `plataforma/comun-web/src/main/java/bo/aportaya/plataforma/web/errores/FallaDeLaBase.java` (1), `plataforma/comun-web/src/main/java/bo/aportaya/plataforma/web/errores/TraduccionDeRestricciones.java` (1), `plataforma/comun-web/src/test/java/bo/aportaya/plataforma/web/CatalogoDeErroresTest.java` (1), `plataforma/comun-web/src/testFixtures/java/bo/aportaya/plataforma/pruebas/web/ContextoWebDePrueba.java` (1), `servicios/aportes/src/main/java/bo/aportaya/aportes/infraestructura/AuditoriaRepositorio.java` (1), `servicios/aportes/src/main/resources/application.yml` (1), `servicios/aportes/src/test/java/bo/aportaya/aportes/AislamientoEsquemaTest.java` (2), `servicios/aportes/src/test/java/bo/aportaya/aportes/BaseDeAportes.java` (1), `servicios/auditoria/src/main/resources/catalogo/catalogo-datos.json` (3), `servicios/auditoria/src/main/resources/openapi/auditoria.yaml` (1), `servicios/auditoria/src/test/java/bo/aportaya/auditoria/CU58SemillasTest.java` (3), `servicios/cumplimiento/src/test/java/bo/aportaya/cumplimiento/FixturaDeCumplimiento.java` (1), `servicios/cumplimiento/src/test/java/bo/aportaya/cumplimiento/FixturaDeUif.java` (4), `servicios/entregas/src/test/java/bo/aportaya/entregas/CU28CuentaHeredadaTest.java` (3), `servicios/entregas/src/test/java/bo/aportaya/entregas/CU28OrdenEnVueloTest.java` (2), `servicios/erp/src/main/java/bo/aportaya/erp/web/PermisosDeContabilidad.java` (1), `servicios/grupos/src/test/java/bo/aportaya/grupos/dominio/EstadosContraElModeloTest.java` (4), `servicios/identidad/src/main/java/bo/aportaya/identidad/dominio/PuedeAutenticarse.java` (1), `servicios/identidad/src/test/java/bo/aportaya/identidad/EsquemaAlDiaRepositorioTest.java` (1), `servicios/inversiones/src/test/java/bo/aportaya/inversiones/BaseDeInversiones.java` (1), `servicios/notificaciones/src/test/java/bo/aportaya/notificaciones/BaseDeAvisosDelCiclo.java` (2), `servicios/notificaciones/src/test/java/bo/aportaya/notificaciones/BaseDeAvisosPorKafka.java` (2), `servicios/notificaciones/src/test/java/bo/aportaya/notificaciones/CU80AvisoDeAccesoTest.java` (4), `servicios/notificaciones/src/test/java/bo/aportaya/notificaciones/CU80AvisosDelCicloTest.java` (1), `servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/dominio/EstadoDeRetiro.java` (1), `servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/infraestructura/LibroDeBilletera.java` (1), `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/AppendOnlyTest.java` (1), `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/BaseDeBilletera.java` (1), `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU24SemillasTest.java` (3), `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/FixturaDeNucleoFinanciero.java` (1), `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/LibroBenchmarkTest.java` (2), `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/LibroRollbackTest.java` (1), `servicios/tarifas/src/test/java/bo/aportaya/tarifas/CU32RechazosTest.java` (1), `servicios/tarifas/src/test/java/bo/aportaya/tarifas/FixturaDeTarifas.java` (1), `servicios/transparencia/src/main/java/bo/aportaya/transparencia/infraestructura/SnapshotRepositorio.java` (1), `servicios/transparencia/src/test/java/bo/aportaya/transparencia/CUTransparenciaRolRealTest.java` (1), `servicios/transparencia/src/test/java/bo/aportaya/transparencia/EtapaCatalogoRepositorioTest.java` (2), `servicios/transparencia/src/test/java/bo/aportaya/transparencia/EtapaRepositorioTest.java` (1), `servicios/transparencia/src/test/java/bo/aportaya/transparencia/FixturaDeTransparencia.java` (3)
- compose-coolify-docker (14 archivos): `.dockerignore` (1), `despliegue/Dockerfile` (4), `despliegue/Dockerfile.esquema` (2), `despliegue/aplicar-esquema.sh` (4), `despliegue/compose/init/00-arranque.sql` (2), `despliegue/diagnosticos/definer_estatico.py` (2), `despliegue/diagnosticos/diagnostico_definer.sh` (1), `despliegue/diagnosticos/security_definer.sql` (1), `despliegue/ensayos/alarmas/ensayo_alarmas.sh` (1), `despliegue/ensayos/arranque/sembrar_usuarios.sh` (1), `despliegue/ensayos/arranque_completo.sh` (1), `despliegue/ensayos/ciclo_central_stack.sh` (1), `despliegue/ensayos/integracion/mundo.py` (1), `despliegue/host/reconstruir-si-cambio.sh` (4)
- script (14 archivos): `scripts/auditar_backend.py` (3), `scripts/catalogo_de_datos.py` (2), `scripts/clave_dev.py` (1), `scripts/extraer_sql.py` (5), `scripts/generar_ddl.py` (14), `scripts/generar_errores.py` (4), `scripts/generar_k8s.py` (1), `scripts/generar_semillas.py` (6), `scripts/generar_volumen_dev.py` (1), `scripts/idempotencia.py` (1), `scripts/inyectar_metadata.py` (1), `scripts/nuevo_servicio.py` (1), `scripts/probar_humo.py` (5), `scripts/verificar_boveda.py` (7)

**seeders/**

- CI (1 archivos): `.github/workflows/boveda-y-esquema.yml` (1)
- Gradle (1 archivos): `bd/build.gradle.kts` (2)
- codigo (21 archivos): `apps/backoffice/src/app/nucleo/catalogo-de-roles.pruebas.ts` (1), `apps/backoffice/src/app/rutas/tablero/dominio/catalogo-de-tableros.ts` (1), `apps/movil/lib/pantallas/identidad/texto_del_contrato.dart` (1), `plataforma/comun-pruebas/src/main/java/bo/aportaya/plataforma/pruebas/barrido/Barrido.java` (2), `plataforma/comun-pruebas/src/main/java/bo/aportaya/plataforma/pruebas/barrido/SinUmbralLiteral.java` (1), `plataforma/comun-pruebas/src/test/java/bo/aportaya/plataforma/pruebas/seguridad/AlarmasContratoTest.java` (1), `plataforma/comun-pruebas/src/test/java/bo/aportaya/plataforma/pruebas/seguridad/MatrizDeAutorizacionContratoTest.java` (2), `servicios/auditoria/src/main/resources/catalogo/catalogo-datos.json` (1), `servicios/auditoria/src/main/resources/catalogo/catalogos-operativos.json` (5), `servicios/auditoria/src/test/java/bo/aportaya/auditoria/CU58SemillasTest.java` (1), `servicios/identidad/src/main/java/bo/aportaya/identidad/dominio/SegregacionDeFunciones.java` (1), `servicios/identidad/src/test/java/bo/aportaya/identidad/CU04RenovacionTest.java` (1), `servicios/identidad/src/test/java/bo/aportaya/identidad/CU69PoliticaVersionadaTest.java` (1), `servicios/identidad/src/test/java/bo/aportaya/identidad/SegregacionDeFuncionesTest.java` (2), `servicios/notificaciones/src/main/java/bo/aportaya/notificaciones/aplicacion/CU80DespacharNotificacion.java` (1), `servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/aplicacion/IndicadoresFinancieros.java` (1), `servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/infraestructura/GuardiaDeCuentasLogicas.java` (1), `servicios/nucleo-financiero/src/main/resources/application.yml` (2), `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU24SemillasTest.java` (1), `servicios/transparencia/src/main/java/bo/aportaya/transparencia/infraestructura/EtapaRepositorio.java` (1), `servicios/transparencia/src/test/java/bo/aportaya/transparencia/EtapaCatalogoRepositorioTest.java` (1)
- compose-coolify-docker (6 archivos): `despliegue/compose/init/00-arranque.sql` (1), `despliegue/ensayos/arranque/sembrar_usuarios.sh` (1), `despliegue/ensayos/politica_invitacion_test.sh` (4), `despliegue/ensayos/proveedor_qr_test.sh` (4), `despliegue/ensayos/sandbox_licencia_test.sh` (3), `despliegue/ensayos/sembrar_test.sh` (3)
- script (5 archivos): `scripts/generar_compose.py` (2), `scripts/generar_ddl.py` (1), `scripts/generar_semillas.py` (8), `scripts/generar_volumen_dev.py` (3), `scripts/verificar_pruebas_web.py` (2)

**carga/**

- codigo (1 archivos): `packages/ui/src/tabla-de-datos/tabla-de-datos.ts` (1)

**nombre suelto en construccion de ruta**

- codigo (5 archivos): `plataforma/comun-pruebas/src/main/java/bo/aportaya/plataforma/pruebas/BaseDePrueba.java` (2), `plataforma/comun-pruebas/src/test/java/bo/aportaya/plataforma/pruebas/seguridad/AlarmasContratoTest.java` (1), `servicios/identidad/src/test/java/bo/aportaya/identidad/SegregacionDeFuncionesTest.java` (2), `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/LibroBenchmarkTest.java` (1), `servicios/transparencia/src/test/java/bo/aportaya/transparencia/EtapaCatalogoRepositorioTest.java` (1)
- compose-coolify-docker (1 archivos): `despliegue/diagnosticos/definer_estatico.py` (1)
- script (10 archivos): `scripts/catalogo_de_datos.py` (1), `scripts/generar_ddl.py` (1), `scripts/generar_k8s.py` (2), `scripts/generar_semillas.py` (1), `scripts/generar_volumen_dev.py` (1), `scripts/inyectar_metadata.py` (2), `scripts/verificar_boveda.py` (1), `scripts/verificar_carriles.py` (3), `scripts/verificar_maqueta.py` (1), `scripts/verificar_seguridad.py` (5)

**ruta desde variable de raiz**

- compose-coolify-docker (6 archivos): `despliegue/diagnosticos/diagnostico_definer.sh` (1), `despliegue/ensayos/alarmas/ensayo_alarmas.sh` (2), `despliegue/ensayos/arranque/lib.sh` (1), `despliegue/ensayos/arranque_completo.sh` (9), `despliegue/ensayos/integracion/correr.sh` (2), `despliegue/ensayos/restauracion/ensayo_restauracion.sh` (1)
- script (1 archivos): `scripts/entrega_simulada.sh` (3)

**ruta relativa ../**

- codigo (4 archivos): `apps/backoffice/e2e/caso-de-cumplimiento.e2e.ts` (3), `apps/backoffice/e2e/restaurar-sesion-visual.e2e.ts` (2), `apps/backoffice/src/app/nucleo/matriz-de-roles-personal.spec.ts` (1), `apps/backoffice/src/app/nucleo/matriz-de-roles.spec.ts` (1)

**ruta anclada /x/**

- CI (1 archivos): `.github/CODEOWNERS` (2)
- codigo (1 archivos): `servicios/auditoria/src/test/java/bo/aportaya/auditoria/consumo/ConsumidorDeCambiosDeAccesoTest.java` (3)
- compose-coolify-docker (2 archivos): `despliegue/Dockerfile.esquema` (1), `despliegue/aplicar-esquema.sh` (3)
- script (1 archivos): `scripts/generar_k8s.py` (1)

**COPY/ADD de Dockerfile con nombre suelto**

- compose-coolify-docker (2 archivos): `despliegue/Dockerfile` (1), `despliegue/Dockerfile.esquema` (1)

**cd/working-directory/-f con nombre suelto**

- CI (1 archivos): `.github/workflows/ci.yml` (5)

**raiz por profundidad dentro de carpeta que se mueve**

- compose-coolify-docker (12 archivos): `despliegue/alertas/evaluar_alarmas.py` (1), `despliegue/compose/base.yml` (2), `despliegue/diagnosticos/definer_estatico.py` (1), `despliegue/diagnosticos/diagnostico_definer.sh` (1), `despliegue/ensayos/alarmas/ensayo_alarmas.sh` (1), `despliegue/ensayos/arranque/lib.sh` (1), `despliegue/ensayos/barrido_de_logs.py` (1), `despliegue/ensayos/ciclo_central_stack.sh` (1), `despliegue/ensayos/integracion/correr.sh` (1), `despliegue/ensayos/restauracion/ensayo_restauracion.sh` (1), `despliegue/ensayos/rotacion/ensayo_rotacion.py` (1), `despliegue/host/crear-topicos.sh` (1)

**nombre suelto en linea propia**

- compose-coolify-docker (1 archivos): `.dockerignore` (2)

