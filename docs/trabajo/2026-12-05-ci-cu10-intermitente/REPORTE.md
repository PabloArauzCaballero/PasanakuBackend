# Reporte — CI: CU10ServidorRealTest intermitente

> **AVANCE: 7 / 7 — 100,0 %.**

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/ci-cu10-intermitente` (desde `origin/dev` 8a2643b8b)
- Peldaño de evidencia alcanzado: `VERIFIED` del diagnóstico (reproducción dirigida antes/después, 60 corridas reales en verde, regresión del módulo y «Los cinco corredores» de CI en verde). No es `REGRESSION_VERIFIED`: la corrida de CI con `--all` tuvo 2 rojos ajenos (gitleaks y OSV, ver abajo).
- **Causa demostrada:** `herramientas/proveedor_simulado/servidor.py` (HTTP/1.0) cerraba el socket tras cada respuesta **sin anunciar `Connection: close`**; `java.net.http` devolvía la conexión al pool y el POST siguiente de `ProveedorPythonLocal.control()` salía por el socket ya cerrado → `HTTP/1.1 header parser received no bytes`. Clase `TEST_BUG` (doble de proveedor).
- **Ya está corregida en `dev`** por a80f53c7b (PR #629, mergeado 2026-12-05T12:44:07Z). El job citado (145663018716, 11:50Z) corrió sobre `refs/pull/628/merge` con base ccf39e71f, **anterior** al arreglo. Este trabajo **no agrega código**: aporta la demostración independiente y la evidencia.
- **Qué hacer con los PRs trabados:** traer `dev` a su rama (merge de `dev`) y re-correr CI; el merge-ref nuevo incluye el arreglo.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Entorno local de integración (postgres:16 + `sql/aplicar.sql`) corriendo CU10 | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU10ServidorRealTest' --rerun` | PASS 8/8 — `evidencia/H1.S1.M1.txt` |
| H1.S1.M2 | Reproducción dirigida del error exacto del CI y su desaparición con la cabecera | `evidencia/repro/correr.sh <antes\|despues> <ms> <n>` | antes: 200/200 forzado, **2/2000 sin forzar**; después: 0/200 y 0/2000 — `evidencia/H1.S1.M2.txt` |
| H1.S1.M3 | CU10+CU11 30 veces seguidas sobre `dev` | `evidencia/repro/bucle.sh 30` | PASS 30/30, 0 `header parser` — `evidencia/H1.S1.M3.txt` |
| H1.S1.M4 | Idem bajo carga (8 procesos ocupados, 4 CPU, load 11) | `evidencia/repro/bucle.sh 30 … carga` | PASS 30/30, 0 `header parser` — `evidencia/H1.S1.M4.txt` |
| H1.S2.M1 | Decisión respaldada: no hace falta código nuevo | ver evidencia | `evidencia/H1.S2.M1.txt` |
| H1.S2.M3 | «Los cinco corredores» en verde en CI sobre el head del PR | `workflow_dispatch` CI run 47557737788, job 145794416259 | PASS, 0 `header parser` — `evidencia/H1.S2.M3.txt` |
| H1.S2.M2 | Regresión del módulo como CI (Testcontainers) | `./gradlew :servicios:nucleo-financiero:test :servicios:nucleo-financiero:integrationTest --rerun-tasks` | BUILD SUCCESSFUL, test 112/112, integrationTest 577/577 — `evidencia/H1.S2.M2.txt` |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Evidencia
- `evidencia/H1.S1.M1.txt` … `H1.S2.M2.txt` — salidas literales.
- `evidencia/regresion-python-kill-test.txt` — la regresión Python de #629 falla 4 subtests (`None != 'close'`) con el servidor viejo y pasa con el actual.
- `evidencia/repro/` — `Repro.java`, `lanzar.py`, `correr.sh`, `bucle.sh` (andamiaje de reproducción, fuera del build).

```text
== servidor.py antes · demora de cierre 0 ms
respuesta GET: HTTP_1_1 Connection=(ausente) | pares GET+POST: 2000 | IOException en POST: 2 | primero i=962: java.io.IOException: HTTP/1.1 header parser received no bytes
== servidor.py despues · demora de cierre 0 ms
respuesta GET: HTTP_1_1 Connection=close | pares GET+POST: 2000 | IOException en POST: 0
```

## No cubierto
- Los bucles M3/M4 corrieron contra una base externa clonada, no con Testcontainers; la regresión M2 sí usó Testcontainers.
- No se reprodujo el fallo con el **test JUnit completo** sobre el servidor viejo (tasa natural ≈ 1/1000 pares); la discriminación antes/después se hizo con `Repro.java`, que replica el patrón de `ProveedorPythonLocal` (mismo cliente, GET y luego POST).
- `RecargasProveedorSimulado` (adaptador) usa su propio `HttpClient`; queda cubierto por la misma cabecera, pero no se ejercitó por separado.
- Las ramas `PERDER_ANTES`/`PERDER_DESPUES` cierran sin respuesta a propósito; no reutilizan conexión (el cliente recibe error) y no se probaron aparte.

## Desvíos del plan
- Ver «Desvíos registrados» en PLAN.md (nombre del archivo de evidencia; interpretación de `test integrationTest`; base externa en M3/M4).
- Tres corridas locales de regresión descartadas por `ENVIRONMENT` del arnés (detalle en `evidencia/H1.S2.M2.txt`).

## Riesgos residuales
- En el run `workflow_dispatch` (`--all`) fallaron «Dependencias, secretos e imagen» (gitleaks marca archivos ajenos: catálogos JSON, informes de otros trabajos, `CU80ProveedoresDePushTest.java`; 0 hallazgos en esta carpeta) y «OSV-Scanner» (la herramienta no escribió resultados). Son ajenos a este cambio y no se tocaron. En los runs `pull_request` del PR, ambos workflows dieron `success`.
- PRs con base de `dev` anterior a 2026-12-05T12:44Z siguen pudiendo fallar en CU10/CU11 hasta que traigan `dev`.
- Si otra herramienta de prueba con `BaseHTTPRequestHandler` (HTTP/1.0) se consume con `java.net.http`, tiene la misma trampa; no se auditó el resto de `herramientas/`.
- Fallos de CI ajenos observados (no tocados): `deep_link_test` iOS, `SalidasSensiblesBarridoTest`.

## Decisiones y ambigüedades
- A1: el pedido asumía la causa viva en `dev`; está corregida por #629. Decisión: no duplicar ni re-hacer el arreglo; entregar diagnóstico + evidencia en un PR solo de documentación. A confirmar con el dueño del repo si prefiere cerrar el PR sin mergear.
- El título del PR nombra la causa como pidió el encargo.
