# Plan — CI: CU10ServidorRealTest intermitente

- Fecha: 2026-12-05 · Repos afectados: PasanakuBackend (monorepo) · Rama: `claude/ci-cu10-intermitente` desde `origin/dev` 8a2643b8b
- Predecesor: PR #629 (`claude/kong-h6-nucleo-intermitente`, commit a80f53c7b, mergeado 2026-12-05T12:44:07Z) — mismo síntoma, evidencia en `docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H6.S1.M5.txt`
- Resultado observable: el job «Los cinco corredores» deja de caer en `CU10ServidorRealTest.cicloCompletoContraElProcesoReal` con `HTTP/1.1 header parser received no bytes`, y quien mergea PRs ajenos no lo ve más.
- Kill-test: correr CU10/CU11ServidorRealTest 30 veces seguidas (y bajo carga de CPU) sobre `dev` actual; un solo `header parser received no bytes` demuestra que NO está cerrado.

## Alcance
- IN: diagnóstico de causa raíz del intermitente; reproducción antes/después; arreglo mínimo SOLO si la causa sigue viva en `dev`; PLAN/REPORTE/evidencia; PR a `dev`.
- OUT: cualquier otro test rojo de CI (deep links iOS, `SalidasSensiblesBarridoTest`); código de producción de `nucleo-financiero`; `gradlew.bat` (diferencia solo de fin de línea).
- Ambigüedades registradas:
  - A1. El pedido asume que la causa sigue viva en `dev`. Hallazgo de descubrimiento: el job citado (145663018716, run 47515713059, 11:50Z) corrió sobre `refs/pull/628/merge` = 624326a ⊕ base ccf39e71f, **sin** a80f53c7b (#629 se mergeó 12:44Z). Supuesto tomado: si la reproducción no falla sobre `dev` actual, no se escribe código nuevo (cambio mínimo = ninguno) y el PR entrega diagnóstico + evidencia. A confirmar con: Pablo Arauz (dueño del repo).

## Hallazgos de descubrimiento (hechos, con ruta)
- `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/ProveedorPythonLocal.java:99-111` — `control()` hace POST con un `HttpClient` compartido (`:52`), sin timeout de petición.
- `herramientas/proveedor_simulado/servidor.py:47` — `BaseHTTPRequestHandler` con `protocol_version` por omisión (HTTP/1.0): cierra el socket tras cada respuesta.
- `servidor.py:56-70` — en `dev` `responder()` ya anuncia `Connection: close` (a80f53c7b). En ccf39e71f (base del job fallido) NO (`git show ccf39e71f:herramientas/proveedor_simulado/servidor.py | grep -c '"Connection", "close"'` → 0).
- `herramientas/proveedor_simulado/test_servidor_adverso.py:73` — regresión Python que exige `Connection: close`.
- CI desde 12:44Z: runs fallidos de «CI» 47529241436, 47530948793, 47542498731, 47543428147 → 0 apariciones de `header parser received no bytes` (otras causas: deep link iOS, `SalidasSensiblesBarridoTest`).

## Hipótesis falsable
H: el servidor cierra tras responder sin anunciarlo; `java.net.http` devuelve la conexión al pool; el POST siguiente del mismo cliente sale por el socket ya cerrado → `header parser received no bytes`. Los GET el JDK los reintenta (idempotentes), los POST no: por eso falla siempre `control()` y siempre después de otro pedido.
Falsación: (a) con el servidor de ccf39e71f y el cierre demorado, GET+POST con el mismo cliente debe fallar; con el de `dev`, no. (b) Si `dev` falla en el bucle de 30 con el mismo error, H no explica todo y hay otra causa.

## H1 — El intermitente de CU10 está diagnosticado con causa demostrada y cerrado
**CA:** Dado `dev` actual, cuando CU10/CU11ServidorRealTest corren 30 veces seguidas y otras tantas bajo carga de CPU, entonces ninguna corrida falla; y dado el servidor previo al arreglo, la reproducción dirigida falla con el mismo error del CI.
**DoD:** salidas antes/después en `evidencia/` · `./gradlew :servicios:nucleo-financiero:test integrationTest` exit 0 · CI del PR en verde.
**Estado:** TODO

### H1.S1 — Causa raíz demostrada
**CA:** la hipótesis H queda confirmada o refutada con un experimento que discrimina antes/después.
**DoD:** `evidencia/H1.S1.M2.txt` con la salida literal.
**Estado:** HECHO — H confirmada

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Entorno: dockerd + postgres:16 + base de prueba como en ci.yml | `integrationTest --tests '*CU10ServidorRealTest'` corre una vez | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU10ServidorRealTest'` → exit 0 o fallo clasificado | HECHO (evidencia/H1.S1.M1.txt) |
| H1.S1.M2 | Reproducción dirigida con `java.net.http` contra servidor.py de ccf39e71f vs `dev` | antes: ≥1 `header parser received no bytes`; después: 0 | `java Repro.java` (scratch) → conteos pegados | HECHO (evidencia/H1.S1.M2.txt) |
| H1.S1.M3 | Bucle real: CU10+CU11 × 30 sobre `dev` | 30/30 exit 0 | script de bucle → 30 líneas `exit=0` | HECHO (evidencia/H1.S1.M3.txt) |
| H1.S1.M4 | Bucle real bajo carga de CPU (nproc×2 procesos ocupados) × 30 | 30/30 exit 0 | idem con carga → 30 líneas `exit=0` | HECHO (evidencia/H1.S1.M4.txt) |

### H1.S2 — Cierre
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Arreglo mínimo si M3/M4 muestran la causa viva; si no, se declara innecesario con evidencia | decisión respaldada por M2-M4 | diff o constancia en REPORTE | HECHO — sin código nuevo (evidencia/H1.S2.M1.txt) |
| H1.S2.M2 | Regresión del módulo | exit 0 | `./gradlew :servicios:nucleo-financiero:test integrationTest` → BUILD SUCCESSFUL | HECHO (evidencia/H1.S2.M2.txt) |
| H1.S2.M3 | PR a `dev` con CI verde | job «Los cinco corredores» success | `gh api .../check-runs` del head del PR | EN CURSO — esperando CI (PR + workflow_dispatch) |

## Desvíos registrados
- DoD de H1.S1: el archivo quedó como `evidencia/H1.S1.M2.txt` (no `repro-antes-despues.txt`).
- H1.S2.M2: `./gradlew :servicios:nucleo-financiero:test integrationTest` se interpretó como los dos tasks del módulo (`integrationTest` sin prefijo corre el de todos los proyectos).
- M3/M4 usaron base externa clonada (rápido); la regresión M2 usó Testcontainers, como CI.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La carrera no se gana en local sin forzarla | Bucle verde no prueba nada por sí solo | M2 fuerza el entrelazado (cierre demorado) fuera del repo, discrimina antes/después |
| Docker sin red a Docker Hub | Sin base no hay integrationTest | mirror.gcr.io + `docker tag`, `--network host` |
