# Plan — Implementar D10, D12, D13 y D14 (decisiones de Pablo 2026-12-08)

- Fecha: 2026-12-08 · Repos afectados: PasanakuBackend (`servicios/transparencia`, `servicios/entregas`, `servicios/garantia`, `servicios/tarifas`, `sql`, `scripts`) · Predecesor: ninguno
- Rama: `claude/impl3-decisiones-producto-20261208` (desde `origin/dev`). Fuente de las decisiones: `docs/trabajo/2026-12-08-decisiones-pablo/DECISIONES.md` (rama `origin/pablo/plataforma/decisiones-20261208`).
- Resultado observable: (D10) transparencia publica el conteo agregado de personas por etapa y el resumen agregado de cierre de un grupo; (D12) las operaciones de subasta y mercado de cupos ya no existen en el contrato de `entregas`; (D13) ejecutar un aval responde 410 con test; (D14) el tarifario guarda, en cada cálculo que convierte moneda, el tipo de cambio oficial del BCB con su fecha y su fuente, sin cotizaciones inventadas.
- Kill-test: (D10) `GET /reputacion/etapas/distribucion` responde 404; (D12) `grep -c 'abrirSubastaDeCupo' servicios/entregas/src/main/resources/openapi/entregas.yaml` ≠ 0; (D13) `ejecutarAval` responde distinto de 410; (D14) un cálculo con conversión sale sin fecha ni fuente del tipo de cambio.

## Alcance
- IN: lo de las cuatro decisiones en los servicios nombrados; regeneración de artefactos derivados del OpenAPI.
- OUT: D11 y D15 (sin código); `PLAN.md` de origen (no se editan; esta fila **cita** la fila que cierra); frontends; despliegues; DROP real en TEST/prod.
- Ambigüedades registradas:
  1. D10 «resumen de cierre de grupo»: el contenido no está definido. Supuesto: solo agregados de eventos de reputación del grupo (cantidad por tipo, personas distintas, positivos/negativos), sin ids de personas. A confirmar con Pablo.
  2. D10 conteo por etapa: cuenta personas con puntaje vigente (quien no tiene historial no se infiere en la etapa base). Sin umbral mínimo de celda (k-anonimato): una etapa con 1 persona la revela como conteo. A confirmar con Pablo/cumplimiento.
  3. D12: la contracción de tablas (`subasta_cupo`, `puja_subasta`, `oferta_turno`, `cesion_derecho`) se declara paso 2 si `cesion_derecho` sigue leída por `RegistroDelFondeo` (hay cesiones vivas con título asignado que mandan sobre el beneficiario; hoy no se puede afirmar que no queden).
  4. D14: la cotización oficial del BCB no se escribe en código ni en seeds: la fuente es una configuración (`aportaya.tarifas.tipo-cambio.*`) y en tests es un doble declarado.

## H1 — D10 · Agregados de reputación en transparencia
**CA:** Dado un conjunto de personas con puntaje vigente, cuando se pide la distribución por etapa, entonces cada etapa del modelo vigente trae su cantidad de personas y ninguna identidad; y dado un grupo del que quien pregunta es integrante, cuando pide el resumen de cierre, entonces recibe solo conteos; quien no es integrante recibe 403.
**DoD:** contrato OpenAPI con las dos operaciones · test de contrato · tests de repositorio contra base real · matriz de autorización negativa · `./gradlew :servicios:transparencia:test` en verde.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Cierra fila de origen | Estado |
|---|---|---|---|---|---|
| H1.S1.M1 | Contrato OpenAPI: `GET /reputacion/etapas/distribucion` y `GET /reputacion/grupos/{grupoId}/resumen-de-cierre` (solo agregados) | El spec compila y genera las interfaces | `./gradlew :servicios:transparencia:compileJava` → BUILD SUCCESSFUL | arenas-e-inicio-75 H2.S2.M1 (parte contrato) | HECHO — spec con `consultarDistribucionPorEtapa` y `consultarResumenDeCierreDeGrupo`; `:servicios:transparencia:compileJava` BUILD SUCCESSFUL; derivados regenerados (2 ejemplos creados) |
| H1.S1.M2 | Casos de uso + repositorio + rutas | Conteos exactos sobre base real; 0 identidades | `./gradlew :servicios:transparencia:test --tests '*Agregados*'` → verde | arenas-e-inicio-75 H2.S2.M1 | HECHO — 2026-12-09 (D10): ya hay Docker; `./gradlew :servicios:transparencia:integrationTest --tests '*AgregadosRepositorioTest*'` rc=0, 6 tests 0 fallas contra PostgreSQL real (Testcontainers): frontera 550→Etapa 2, tope incluido, sin puntaje no cuenta, grupo sin hechos → ceros, no integrante → acceso denegado, sin ids de persona (evidencia/H1-integracion-repositorio.txt). Nota: el plan decía 7 casos; el archivo tiene 6 (los 7 de la estimación inicial no existen). Con H1.S1.M3 (webTest 9/9) la fila queda cerrada.
| H1.S1.M3 | Test de contrato y de autorización negativa (sin token, rol insuficiente, no integrante, sin ids en el cuerpo) | 401/403 y esquema sin campos de persona | `./gradlew :servicios:transparencia:webTest` → verde | arenas-e-inicio-75 H2.S2.M1 | HECHO — `AgregadosWebTest` 9/9; webTest del módulo 64 tests, 0 fallos (evidencia/H1-webtest.txt); `test` de transparencia y auditoría BUILD SUCCESSFUL. Ojo: es un test de contrato con la capa de aplicación doblada, no prueba persistencia |

## H2 — D13 · Aval entre participantes retirado (410)
**CA:** Dado cualquier usuario, cuando llama `ejecutarAval`, entonces recibe 410 `AP-CU26-08` y no cambia nada.
**DoD:** test web de garantía en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Cierra fila de origen | Estado |
|---|---|---|---|---|---|
| H2.S1.M1 | Correr el test existente `IncumplimientosControllerWebTest` (410 AP-CU26-08) y confirmar que ejercita la ruta real | El test pasa | `./gradlew :servicios:garantia:test --tests '*IncumplimientosControllerWebTest*'` | tanda2-l2 H1.S3.M6 | HECHO — `./gradlew :servicios:garantia:webTest --tests '*IncumplimientosControllerWebTest*'` BUILD SUCCESSFUL, ReclamoEnCurso 3/3 incl. «ejecutar el aval responde 410 AP-CU26-08» (evidencia/H2.M1-aval-410.txt) |

## H3 — D12 · Subastas de cupo retiradas
**CA:** Dado el contrato de `entregas`, cuando se busca subasta/mercado de cupos, entonces ninguna operación existe y los artefactos derivados están regenerados; las tablas se contraen solo si es seguro.
**DoD:** `grep` de operaciones vacío en el OpenAPI · `./gradlew :servicios:entregas:test` verde · derivados regenerados sin diff residual.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Cierra fila de origen | Estado |
|---|---|---|---|---|---|
| H3.S1.M1 | Quitar del OpenAPI de entregas las 10 operaciones y sus esquemas; quitar los métodos 410 del controlador | Ninguna operación de subasta/mercado en el spec ni en el controlador | `grep -c -E 'SubastaDeCupo\|pujarEnSubasta\|publicarOferta\|listarOfertas\|cancelarOferta\|comprarOferta\|consultarOfertaParaPago' servicios/entregas/src/main/resources/openapi/entregas.yaml` → 0 operationId | tanda2-l2 H1.S1.M2 (parte contrato) | HECHO — evidencia/H3-retiro-contrato.txt; spec 3.0.0; test `SubastaYMercadoFueraDelContratoWebTest` reemplaza a `CesionRetiradaWebTest` (la exigencia cambió por D12: ya no 410, ahora sin ruta) |
| H3.S1.M2 | Regenerar derivados (catálogo de operaciones, ejemplos simulados, postman, gateway) | Sin referencias huérfanas | scripts de `scripts/` que correspondan, `git diff --stat` | tanda2-l2 H1.S1.M2 | HECHO — postman, catálogo de operaciones, gateway (`--verificar` exit 0), clientes Dart, ejemplos del simulado (10 borrados) |
| H3.S1.M3 | Pruebas de entregas verdes tras el retiro | Suite verde | `./gradlew :servicios:entregas:test` | tanda2-l2 H1.S1.M2 | HECHO — `test` y `webTest` BUILD SUCCESSFUL |
| H3.S1.M4 | Contracción de tablas: decidir y declarar (paso 2 si `cesion_derecho` sigue leída) | Declarado con evidencia de la lectura viva | `grep -rn cesion_derecho servicios/*/src/main` | tanda2-l2 H1.S1.M2 (parte tablas) | HECHO — 2026-12-09 (D12): la fila pide DECIDIR y DECLARAR; paso 2 declarado con la lectura viva demostrada: `grep -rn cesion_derecho servicios/*/src/main --include=*.java` → solo `entregas/infraestructura/CesionRepositorio.java:22` (evidencia/H3.M4-tablas-paso2.txt, re-corrido hoy, mismo resultado). La contracción real pasó a la fila nueva H3.S1.M5 (corrección de plan, regla 20.6.7).
| H3.S1.M5 | Contraer `subasta_cupo`, `puja_subasta`, `oferta_turno`, `cesion_derecho` (`CONTRAER_L2S1M2`) y retirar `CesionRepositorio` | Tablas fuera del esquema, deriva en verde, sin cesión viva sin resolver | conteo de filas vivas en TEST con respaldo restaurado + `scripts/generar_ddl.py` + verificación de deriva | tanda2-l2 H1.S1.M2 (parte tablas) | A MEDIAS — Qué anda: ninguna clase usa las 3 tablas; `CesionRepositorio` solo lee `cesion_derecho`; el mecanismo `CONTRAER_*` existe y aborta si hay filas. Qué no anda: las 4 tablas siguen en el esquema. Qué falta exactamente: (1) conteo en TEST con respaldo restaurado (requiere TEST, que esta sesión no toca: acción destructiva sobre algo compartido), (2) resolver cesiones vivas, (3) retirar `CesionRepositorio`/`RegistroDelFondeo`, (4) regenerar DDL y verificar deriva. Dónde quedó: sin cambios de esquema, compila. · 2026-12-09 (dec4): paso (3) ya está en `dev`: ninguna clase Java de `servicios/` menciona `CesionRepositorio` ni las 4 tablas (`grep -rn` vacío); `CONTRAER_L2S1M2 = True` en `scripts/modelo.py:214` y el contract `sql/15_infra/contract_l2s1m2_subastas.sql` está generado. Simulacro de tres niveles del contract en una copia descartable con las 4 tablas como DOBLE mínimo (id/FK): 1 fila en `cesion_derecho` → aborta sin borrar; 1 fila en la hija `puja_subasta` → aborta sin borrar; 0 filas → DROP de las 4 sin CASCADE; segunda corrida idempotente (`2026-12-09-dec4-cierres/evidencia/H1S1M3-contraer-simulacro.txt`). Quedan SOLO (1) el conteo en TEST con respaldo restaurado y (2) aplicar el contract allí: acción destructiva sobre algo compartido, de Pablo. El doble NO es el conteo real de TEST. · dec8 lote5 (2026-12-10): Quedan SOLO el conteo en TEST con respaldo restaurado y aplicar el contract allí (acción destructiva sobre algo compartido, de Pablo); TEST no responde desde la sesión. |

## H4 — D14 · Tipo de cambio oficial del BCB con fecha y fuente en tarifas
**CA:** Dado un cálculo del tarifario que convierte entre monedas, cuando se ejecuta, entonces guarda el tipo de cambio, su fecha y su fuente (`BCB`); si la fuente no responde o devuelve algo inválido, el cálculo falla cerrado sin inventar un valor.
**DoD:** puerto + doble declarado + tests en tres niveles (correcto, límite, inválido) · `./gradlew :servicios:tarifas:test` verde.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Cierra fila de origen | Estado |
|---|---|---|---|---|---|
| H4.S1.M1 | Descubrir dónde el tarifario usa tipo de cambio hoy | Hechos con ruta en la evidencia | `grep` pegado en `evidencia/` | tanda2-l3l5 H1.S2.M8 | HECHO — hallazgo: el `tipoCambio` que hoy existe en `tarifas` es el TIPO DE CAMBIO DEL TARIFARIO (INCREMENTO/REDUCCION/…, `EntradaPublicacion.tipoCambio`), no una cotización; la conversión de moneda no existía (CU-30 leía un importe en USD como si fuera BOB). `catalogo.tipo_cambio` ya trae `fuente` (BCB/MANUAL/PROVEEDOR) y `fecha`; `svc_tarifas` tiene SELECT en `catalogo`. Ver REPORTE (ambigüedad 5) |
| H4.S1.M2 | Puerto `FuenteDeTipoDeCambio` (fuente configurable) + validación de la cotización | Rechaza ≤ 0, fecha futura, vencida, otra fuente o par equivocado | `./gradlew :servicios:tarifas:test --tests '*ConversionConTipoDeCambioOficialTest*'` | tanda2-l3l5 H1.S2.M8 | HECHO — 11/11 (evidencia/H4-conversion-test.txt) |
| H4.S1.M3 | Doble declarado en tres niveles y guardado en el cálculo (valor, fecha, fuente) | Correcto, límite e inválido pasan | `./gradlew :servicios:tarifas:test --tests '*TipoDeCambio*'` | tanda2-l3l5 H1.S2.M8 · cierre 2026-12-09 (D29, Pablo: descarga diaria automática del BCB con URL, fecha y hora; vencida → conversión rechazada): formato real verificado contra https://www.bcb.gob.bo/ (evidencia/H3.S1.M1.txt y evidencia/bcb/). Tarea `CotizacionOficialDiaria` (08:00 y 12:00 La Paz, ShedLock, métricas y `ALERTA D29` en el log) → `CargarTipoDeCambioOficial` → `catalogo.tipo_cambio` (nueva columna `fuente_url`, CK R-TAR-21, INSERT/UPDATE de `svc_tarifas` por ADR-029; si falla no inventa y alerta; segunda corrida no duplica). Doble con HTML grabado en tres niveles (Lector 27/0, descarga HTTP 5/0, orquestación 7/0) y CU30TipoDeCambioTest 3/0 + TipoDeCambioRepositorioTest 6/0 con base real (tarifas test 73/0, webTest 66/0, integrationTest 167/0): evidencia/H3.S1.M2-M3.txt | HECHO |

## H5 — Cierre
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | `git merge origin/dev`, gates del módulo, REPORTE.md, un PR a dev | PR abierto, REPORTE escrito | `python3 .claude/hooks/plan_status.py --root .` | HECHO — merge «Already up to date»; `spotlessCheck` de entregas/transparencia/tarifas BUILD SUCCESSFUL; test+webTest de entregas, transparencia, tarifas y garantía en verde (evidencia/gates-finales.txt); REPORTE.md escrito; PR en el cuerpo del reporte |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Gradle necesita Postgres en 5433 para jOOQ | no compila | cluster local 16 en 5433 con `sql/aplicar.sql` (hecho) |
| Retirar operaciones rompe consumidores | contrato | solo estaban en 410 y `deprecated`; se buscó consumidor en el repo (ninguno) |
