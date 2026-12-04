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
