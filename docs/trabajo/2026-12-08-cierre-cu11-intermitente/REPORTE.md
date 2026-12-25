> **AVANCE: 6 / 6 — 100,0 %** (microtareas HECHO). Hito H1 en **A MEDIAS**: la regresión `integrationTest` completa dio 28 rojos de entorno (sin Docker / BD sin semillas), ninguno en CU-10/CU-11.

# Reporte — Cierre del intermitente CU11ServidorRealTest.corteAntesDeLlegar

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: claude/cierre-cu11-intermitente-20261208 (desde origin/dev efe586a58)
- Peldaño de evidencia alcanzado: `TESTED` (dirigido y `:test` en verde; kill-test causal). No `REGRESSION_VERIFIED`: ver No cubierto.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | BD PG16 descartable en 5433 + `sql/aplicar.sql` | `psql -f sql/aplicar.sql` | rc=0 |
| H1.S1.M2 | Bucle sobre dev: x40 (4 CPU) y x100 (1 CPU + carga) | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU11ServidorRealTest' --rerun` (@RepeatedTest temporal, no commiteado) | 44/0 y 104/0 — `evidencia/bucle-dev-x100-1cpu-carga-verde.xml`. El intermitente **no se reproduce** sobre dev |
| H1.S1.M3 | Causa demostrada con kill-test: mismo retardo de cierre (50 ms), solo cambia `Connection: close` | idem x30 | sin cabecera 34/34 rojo, con la firma `HTTP/1.1 header parser received no bytes`; con cabecera 34/34 verde — `causa.txt` |
| H1.S1.M4 | Corrección: ya en dev (9d5252708, H6.S1.M5). Sin cambio de código de producto ni arnés | — | verde post-fix = M2 |
| H1.S1.M5 | `:servicios:nucleo-financiero:test` | `./gradlew :servicios:nucleo-financiero:test` | 145 tests, 0 fallos, rc=0 — `test-nucleo-financiero.txt` |
| H1.S1.M6 | Filas H3.S3.M9 (mvp-ciclo-central) y H2.S1.M1 (intermitentes-cu64-cu11) cerradas con evidencia | diff | — |

Gates: `python -m unittest herramientas.proveedor_simulado.test_servidor_adverso` → 16 OK (`unittest-servidor-adverso.txt`, incluye el guardia de la cabecera).

## A medias
### H1 — regresión integrationTest completa
- Qué anda: las 23 clases CU10/CU11 (incl. `CU11ServidorRealTest`) pasan en la corrida completa; 601 tests, 28 rojos.
- Qué no anda: 27 rojos por Docker ausente (`Previous attempts to find a Docker environment failed`) o contexto Spring que depende de él; 1 (`CU40Test`, `fn_lim_evaluar`) por mi BD sin semillas/funciones. Clasificación: ENVIRONMENT/DATA, no producto.
- Qué falta exactamente: correr `:servicios:nucleo-financiero:integrationTest --rerun-tasks` con Docker (CI) — la sesión previa lo dejó en 642/0.
- Dónde quedó: rama con solo docs; compila.

## Pendiente
Ninguna.

## Evidencia
`evidencia/`: causa.txt, bucle-dev-x100-1cpu-carga-verde.xml, kill-test-sin-cabecera-con-retardo-x30.xml, kill-test-con-cabecera-con-retardo-x30-verde.xml, test-nucleo-financiero.txt, integrationTest-nucleo-financiero.txt, unittest-servidor-adverso.txt.

## No cubierto
- La firma se reprodujo solo con un retardo de cierre inyectado; sobre dev sin inyección no hay forma de reproducirla (0/244 corridas). No se observó el avistamiento original de CI.
- Regresión integrationTest completa y gates de seguridad/dinero: no aplican (sin cambio de código); la regresión quedó por entorno.
- Dos kill-tests y el bucle son temporales y fueron revertidos (`git status` limpio salvo docs).

## Desvíos del plan
El plan preveía corregir si había causa; la causa ya estaba corregida en dev. Se documentó y se cerraron las filas.

## Riesgos residuales
Con BD externa reutilizada, las fixturas de billetera chocan en `uq_usuario_telefono_e164` en la 2.ª corrida (no ocurre con el contenedor por JVM). Anotado, no tocado (fuera de alcance).

## Decisiones y ambigüedades
- `CU11ServidorRealTest` corre en `integrationTest`; `:servicios:nucleo-financiero:test` lo excluye (el encargo pedía `:test`: se corrieron ambos).
- Se usó PG16 local descartable en 5433 (precedente: 2026-12-06-adjuntos-minio-real); no se tocó `gradlew.bat` modificado localmente en el checkout principal (se trabajó en un worktree).
