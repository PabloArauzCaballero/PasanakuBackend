# Entrega — Lote E (orden de carpetas) · solo H2.S1 (Mapa)

> **AVANCE DEL LOTE EN ESTE TURNO: 2 / 2 — 100 %** (alcance: H2.S1.M1 y H2.S1.M2). H2.S2 y H2.S3 siguen en
> `TODO` a propósito: esperan que entren #574 y #588 a #591.

- Rama: `claude/kong-e-mapa`, desde `origin/dev`. Se fast-forwardeó a `f9d5a5977` (#592) antes de medir.
- Rol: `sesiones/EJECUTOR.md`. Ejecutor: EJEC-E1. El alcance vino de la orden del orquestador; no hay `lote-E.md`.
- Peldaño: `DISCOVERED` (regla 30). El trabajo es de análisis: no se movió ni se modificó ningún archivo
  fuera de `docs/trabajo/2026-12-02-kong-capturas-microservicios/`.

| ID | Microtarea | Estado | Comando del DoD | Evidencia |
|---|---|---|---|---|
| H2.S1.M1 | Mapa origen → destino de las 48 entradas versionadas de la raíz: 12 se mueven (11 cambian de ruta y `herramientas/` recibe `tools/`), 36 se quedan con su motivo, 0 choques de destino, 6 ambigüedades (AMB-E1 a E6) | HECHO | `bash docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H2.S1.M1-mapa.sh` → exit 0, que incluye `git ls-files \| cut -d/ -f1 \| sort -u \| wc -l` → 48; `ls -d infra docs/planes … herramientas/extraer_anexos.py` → 7 × `No such file or directory` | `evidencia/H2.S1.M1.txt`, `evidencia/H2.S1.M1-mapa.sh` · `inventario/mapa-carpetas.md` §1 |
| H2.S1.M2 | Referencias por ruta: 19 patrones: 13 por ruta (incluido `evidencia/` amplio, que no suma) y 6 transversales, clasificadas en 10 tipos, con los históricos separados. Total 11 417 líneas: 8 768 históricas, 233 del trabajo activo y 2 416 en otros archivos vivos. Hay 320 fuera de comentario | HECHO | `python3 docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H2.S1.M2-referencias.py [--lista]` → exit 0 | `evidencia/H2.S1.M2.txt`, `evidencia/H2.S1.M2-lista.txt`, `evidencia/H2.S1.M2-referencias.py` · `inventario/mapa-carpetas.md` §2 |

## Ambigüedades (detalle en `inventario/mapa-carpetas.md` §1.3)

- **AMB-E1**: `→ infra/`, ¿con subcarpeta o aplanado? Supuesto: con subcarpeta (`infra/despliegue/`, …).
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
