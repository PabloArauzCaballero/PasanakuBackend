# Plan — EJEC-7 · Importe con moneda en el contrato de nucleo-financiero (UX-P-02)

- Fecha: 2026-12-01 (ejecutado 2026-12-02) · Repos afectados: PasanakuBackend · Rama: `claude/mvp-ejec7-importe-con-moneda` (base `dev` `da44e755`)
- Orquestadora: session_01979NUjuGtxGjtpR6w8PLXu · Predecesor: ambigüedad A-7 (carril A backoffice, `docs/trabajo/2026-10-16-backoffice-carril-a/`)
- Resultado observable: quien consulta `GET /contabilidad/cierres` y `GET /contabilidad/reversos` recibe, al lado de
  cada importe, la moneda ISO-4217 tomada de su fuente real (el recaudo informado al cerrar / la transacción del mayor),
  sin que se quite ni renombre ningún campo existente.
- Kill-test: un `ReversoEnLista` o `CierreDiarioEnLista` (de un cierre nuevo) sin `moneda` en la respuesta real contra
  Postgres; o un `BOB` literal en el código de producción que la produzca.

## Alcance
- IN: `servicios/nucleo-financiero/**` (contrato, repositorios, casos de uso, controller, tests); clientes generados
  de nucleo-financiero (`clientes/angular/nucleo-financiero`, `clientes/dart/nucleo-financiero`, regenerados por
  `generarClientes`); este directorio.
- IN por exigencia del generador de esquema (desvío declarado, ver «Decisiones»): `docs/entidades/03_aportes_pagos_qr.puml`
  (una línea: `moneda : CHAR(3) <<NULL>>` en `cierre_diario`), `scripts/generar_ddl.py` (una entrada en
  `COLUMNAS_AGREGADAS`) y lo que `generar_ddl.py` regenere en `sql/` para esa columna.
- Desvío registrado (2026-12-02): `postman/` regenerado (lo exige el CI); el catálogo de operaciones NO (toca `apps/**` y
  `servicios/auditoria/**`), ver H1.S2.M4 → hecho en H3.S1.M1.
- OUT: `apps/**` (EJEC-3/EJEC-4), los demás servicios (solo barrido de lectura), seeds de `seeders/`/`sql/61_dev`,
  backfill de cierres históricos.
- Ambigüedades registradas:
  - **AMB-1 · Cierres históricos y días sin recaudo.** `cierre_diario` nunca guardó la moneda. Las filas viejas no tienen
    fuente real de la que derivarla, y un día sin recaudo (`porMoneda` vacío) no tiene moneda. Supuesto: `moneda` es
    `null` en esos casos y el contrato lo declara («moneda no registrada»); nunca se supone BOB. Backfill desde el
    recaudo de `aportes` = trabajo aparte. Confirmar con: Pablo Arauz (dueño del modelo M3) / orquestadora.
  - **AMB-2 · Respuesta con `additionalProperties: false`.** Agregar una propiedad a una respuesta es compatible para
    los clientes generados (Angular ignora claves extra; dart-dio con json_serializable también). Un cliente que valide
    estrictamente con el esquema viejo la rechazaría. Supuesto: no hay tal cliente (los consumidores son los generados).

## H1 — Los importes de nucleo-financiero viajan con su moneda
**CA:** Dado un reverso o un cierre registrado, cuando Tesorería/Auditoría lista `/contabilidad/reversos` o
`/contabilidad/cierres`, entonces cada fila trae `moneda` (ISO-4217) de su fuente real, y los campos existentes siguen
iguales.
**DoD:** compilación + tests web + integración contra Postgres real en verde; regresión `nucleo-financiero`; deriva
de esquema verificada; clientes regenerados; verificador de contratos del repo. Salidas en `evidencia/`.
**Estado:** HECHO (sin E2E de UI ni despliegue; peldaño TESTED)

### H1.S1 — Contrato y backend
**CA:** El contrato declara `moneda` en `ReversoEnLista` (requerida) y `CierreDiarioEnLista` (requerida, nullable) y el
backend la devuelve desde la base.
**DoD:** tests dirigidos en verde contra Postgres real.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Barrido del contrato de nucleo-financiero: todo importe sin moneda | Lista archivo:línea completa | `python3 evidencia/barrido_importes.py servicios/nucleo-financiero/...yaml` → lista | HECHO (`evidencia/H1.S1.M1-barrido-nucleo.txt`) |
| H1.S1.M2 | Esquema: `cierre_diario.moneda CHAR(3) NULL` por el generador | `generar_ddl.py` regenera; el ADD COLUMN aparece en `columnas_agregadas.sql`; la tabla nace con la columna | `python3 scripts/generar_ddl.py` exit 0 + `git diff --stat sql/` | HECHO (`evidencia/H1.S1.M2-*.txt`) |
| H1.S1.M3 | Contrato: `moneda` en `ReversoEnLista` y `CierreDiarioEnLista` (+ descripciones A-7 actualizadas) | El yaml valida y el servidor generado compila | `./gradlew :servicios:nucleo-financiero:compileJava` exit 0 | HECHO (compileJava BUILD SUCCESSFUL) |
| H1.S1.M4 | Reverso: la moneda sale de `transaccion_billetera.moneda` (JOIN por `transaccion_original_id`) | Cada `ReversoEnLista` trae la moneda de la transacción original | test de integración del repositorio contra Postgres | HECHO (`evidencia/H1.S1.M4-M5-*.txt`) |
| H1.S1.M5 | Cierre: CU-51 guarda la moneda del recaudo; el listado la devuelve (null si no hay) | Cierre nuevo con recaudo BOB/USD → `moneda` = esa; día sin recaudo → null | test de integración + web | HECHO (`evidencia/H1.S1.M4-M5-*.txt`) |
| H1.S1.M6 | Tests web del controller actualizados (moneda presente / null) | `CustodiaControllerWebTest`/`ContabilidadController` tests en verde | `./gradlew :servicios:nucleo-financiero:webTest` | HECHO (`evidencia/H1.S1.M6-webtest-dirigido.txt`) |

### H1.S2 — Clientes y verificación
**CA:** Los clientes generados exponen `moneda`; regresión del servicio en verde.
**DoD:** `generarClientes` exit 0; regresión completa del servicio contra Postgres real.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Regenerar clientes Angular y Dart de nucleo-financiero | Los modelos `cierre_diario_en_lista`/`reverso_en_lista` tienen `moneda` | `./gradlew :servicios:nucleo-financiero:generarClientes` + grep | HECHO (`evidencia/H1.S2.M1-clientes.txt`) |
| H1.S2.M2 | Regresión del servicio (test + webTest + integrationTest) | Todo en verde | `./gradlew :servicios:nucleo-financiero:test webTest integrationTest` | HECHO (`evidencia/H1.S2.M2-regresion-servicio.txt`: 109+113+516 PASS, 0 fallos) |
| H1.S2.M3 | Verificadores del repo (contratos, deriva de esquema) | exit 0 o hallazgos ajenos declarados | `python3 scripts/verificar_contratos_limites.py`, verificación de deriva | HECHO (`evidencia/H1.S2.M3-verificadores.txt`, `H1.S2.M3-postman.txt`) |
| H1.S2.M4 | Catálogo de operaciones regenerado (paso de CI) | `generar_catalogo_operaciones.py` sin divergencia | `git diff --exit-code` de los 2 catálogos | DESCARTADO — absorbido por H3.S1.M1 tras la autorización de la orquestadora (2026-12-02) |

## H2 — Barrido de solo lectura del resto de los servicios
**CA:** Tabla servicio → archivo:línea → campo de cada importe sin moneda, sin tocar ningún contrato ajeno.
**DoD:** script de barrido corrido, salida en `evidencia/`, tabla en el REPORTE.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Barrido de los 14 contratos restantes | Tabla completa en el REPORTE; `git diff servicios/` sin otros servicios | `python3 evidencia/barrido_importes.py servicios/*/...yaml` | HECHO (`evidencia/H2-barrido-clasificado.md`) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Columna nueva en base desplegada no existe | 500 al listar cierres | `ADD COLUMN IF NOT EXISTS` vía `15_infra/columnas_agregadas.sql` (mecanismo existente) |
| Cierres viejos sin moneda | La UI sigue mostrando «moneda no registrada» en ellos | Declarado (AMB-1); `null` explícito en el contrato |
| Postgres no disponible en el contenedor | Sin integración real | Testcontainers/Docker; si no, `BLOCKED` con evidencia |

## H3 — Correcciones de la revisión REV-7 (FAIL, `claude/mvp-rev7-moneda` @ eb485025)
**CA:** Dada la rama EJEC-7, cuando corren los pasos de CI que tocan contratos, catálogos, criterios y frontend, entonces
todos terminan en verde, y la base rechaza una moneda fuera de dominio en `cierre_diario`.
**DoD:** cada paso de `.github/workflows/ci.yml` afectado corrido con su salida literal en `evidencia/H3-*`.
**Autorización:** la orquestadora autorizó (2026-12-02) regenerar los derivados de `apps/backoffice/**` y
`servicios/auditoria/**` con sus generadores; nada más de `apps/`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | R7-01 regenerar catálogo de operaciones | diff vacío tras regenerar | paso CI «Catálogo de operaciones … sin divergencia» exit 0 | HECHO (`evidencia/H3-ci-pasos.txt`, exit 0) |
| H3.S1.M2 | R7-02 criterio gherkin de CU-14 «reverso en USD» en la bóveda | `verificar_criterios.py` exit 0 | `python3 scripts/verificar_criterios.py` | HECHO (`evidencia/H3-ci-6d-verificar-criterios.txt`) |
| H3.S1.M3 | R7-03 catálogo de datos con `cierre_diario.moneda` | paso 6i exit 0 | `catalogo_de_datos.py --escribir && git diff --exit-code` | HECHO (`evidencia/H3-ci-pasos.txt`, 6i exit 0) |
| H3.S1.M4 | R7-04 ejemplos del simulado con `moneda` (uno null) | prueba de contrato del simulado y specs del backoffice en verde | `vitest` de `ejemplos-contra-esquema` + specs de cierres/reversos | HECHO (`evidencia/H3-ci-f2-simulado.txt` 427/427 + control rojo; `H3-ci-f2-backoffice.txt` 1434/1434) |
| H3.S1.M5 | R7-05 CHECK de dominio `ck_cierre_diario_moneda` (fuente: Restricciones.md) + lectura sin 500 | la base rechaza `'XYZ'`; listado no cae | `psql` INSERT inválido → error · integrationTest | HECHO (`evidencia/H3-esquema-actualizacion-fk-activas.txt`, `H3-R7-05-R7-08-integracion.txt`, `H3-ci-4b-errores-catalogo.txt`) |
| H3.S1.M6 | R7-07 re-evidencia del camino de actualización con fila previa y FK activas | fila previa queda con `moneda` NULL | `psql` sobre base dev → aplicar rama | HECHO (`evidencia/H3-esquema-actualizacion-fk-activas.txt`) |
| H3.S1.M7 | R7-08 mensaje AP-CU51-07 actualizado | el texto ya no dice «no modela moneda» | integrationTest CU51CierreDesdeContabilidad | HECHO (`evidencia/H3-R7-05-R7-08-integracion.txt`) |
| H3.S1.M8 | R7-06/09/10/11 REPORTE corregido: todos los pasos de CI, reversibilidad, Info registradas | REPORTE sin sobre-afirmación | lectura + `plan_status.py` | HECHO (REPORTE reescrito con los pasos de CI, reversibilidad e Info; `evidencia/H3-regresion-servicio.txt` 739/739) |

## H4 — B-47 (S1, dinero): la reversa no deja contra-asiento en el mayor
Origen: orquestadora (2026-12-02), hallado por EJEC-5 (`claude/mvp-ejec5-punta-a-punta` @ 25559c9e, fallo B7). Nota: la
orquestadora dice que esta rama ya está integrada, pero `origin/dev` sigue en `da44e755` (no contiene EJEC-7): va como
commits nuevos sobre la misma rama.
**CA:** Dada una transacción de billetera con asiento en el mayor, cuando otra persona autoriza su reverso, entonces en la
MISMA transacción de base se escriben el espejo en billetera y el contra-asiento (inverso del original, `REVERSADO`,
enlazado por `asiento_reversa_id`), el espejo nace apuntando a ese contra-asiento, el mayor y la billetera quedan
cuadrados para esa operación, y reintentar la autorización nunca deja un segundo contra-asiento (la base lo impide).
**DoD:** reproducción en rojo antes del fix; integración en verde contra Postgres real con `SET LOCAL ROLE
svc_nucleo_financiero`; `ci_pasos.sh` «FALLOS: ninguno»; regresión del servicio con `--rerun-tasks`; evidencia 91.6.
**Estado:** HECHO (peldaño TESTED: sin E2E contra el stack real; datos de TEST sin verificar → DECISION_REQUIRED)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Reproducir B7: aporte aplicado (con asiento) → reverso autorizado con rol `svc_nucleo_financiero` → 0 contra-asientos | la prueba nueva falla por 0 contra-asientos | `integrationTest --tests '*CU14ContraAsientoTest'` en ROJO, salida pegada | HECHO (`evidencia/H4-S1-M1-reproduccion-rojo.txt`: 4 FAIL «Expected size: 1 but was: 0»; 1 TEST_BUG de contexto clasificado) |
| H4.S1.M2 | R-AUD-15 en la base: un asiento se reversa una sola vez (`uq_asiento_contable_reversa_unica`, índice único parcial), por `docs/Restricciones.md` → `generar_ddl.py` | un segundo contra-asiento del mismo original se rechaza por nombre | `psql` + prueba «rechaza por R-AUD-15» | HECHO (`uq_asiento_contable_reversa_unica`; «rechaza por R-AUD-15» PASS; `erroresCatalogo` → R-AUD-15) |
| H4.S1.M3 | CU-14 escribe el contra-asiento con CU-24 (`reversar`) en la misma transacción y enlaza el espejo (`registrarVinculada`) | contra-asiento = inverso exacto, debe = haber, espejo.asiento_contable_id = contra-asiento | prueba dirigida en verde | HECHO (`evidencia/H4-S1-M3-M4-dirigidas-verde.txt` 5/5; mutante M1 muerto, `H4-mutantes.txt`) |
| H4.S1.M4 | Tests: reversa simple · reversa duplicada (reintento de autorización y doble autorización concurrente) · original sin asiento (no inventa uno) · restitución (sin espejo ⇒ sin contra-asiento) · cuadre mayor vs billetera con consulta pegada · reversa parcial | todos en verde; parcial = SKIP declarado si el contrato no la admite | `integrationTest --tests '*CU14*'` | HECHO (5/5 + vecinas 119/119, `H4-S1-M4-vecinos.txt`; parcial = SKIP: el contrato no la admite) |
| H4.S1.M5 | Datos existentes: reversos EJECUTADOS cuyo original tiene asiento y sin contra-asiento, en semillas/datos | consulta de detección pegada; si hay, plan retroactivo como DECISION_REQUIRED de Pablo, sin tocar datos | `psql` sobre base con semillas + grep de semillas | HECHO (`evidencia/H4-S1-M5-datos-existentes.txt`: 0 en semillas; datos de TEST/EJEC-5 → DECISION_REQUIRED de Pablo) |
| H4.S1.M6 | Cierre: `ci_pasos.sh` «FALLOS: ninguno» + regresión de nucleo-financiero `--rerun-tasks` + evidencia 91.6 + REPORTE | todo en verde | salidas en `evidencia/H4-*` | HECHO (`evidencia/H4-ci-pasos.txt` «FALLOS: ninguno» @678ecdac; `H4-regresion-servicio-rerun.txt` 744/744; `H4-dinero-91-6.txt`) |
| H4.S1.M7 | Cifras citadas 194 → 195 restricciones (R-AUD-15) en `planes/00`, `planes/05`, `planes/06` y `docs/Seguridad.md` (precedente `16f71a67`) | 6 y 6b exit 0 | `ci_pasos.sh` | HECHO (`evidencia/H4-ci-pasos.txt`: 6 y 6b exit 0) |

Simulación de la regla 65: no aplica (ningún colaborador externo: CU-14 y CU-24 viven en este servicio).

## H5 — B-47 precisión (R5-17 de REV-5): tres fuentes, billetera / mayor / obligación de `aportes`
Origen: orquestadora (2026-12-02), R5-17 de `claude/mvp-rev5-punta-a-punta` @ 825cad0a.
**Hallazgos (descubrimiento, con ruta):**
- La bóveda **no** define qué pasa con una cuota PAGADA cuyo aporte se reversa por CU-14. Lo más cercano es
  `CU21CompensarAporte` (pago → `REVERSADO`, obligación → pendiente/`EN_MORA`), pero cubre solo el aporte que el libro
  **nunca aplicó**. REV-5 propone que el dueño decida entre CU-14 y CU-19 (reembolso de aportes). → **DECISION_REQUIRED (Pablo)**.
- `aportes` no consume `nucleo_financiero.transaccion_reversada` y no guarda el `transaccionId` del aporte aplicado
  (grep en `servicios/aportes/src/main`: 0). Hoy no podría identificar la obligación a partir del evento.
- `transaccion_reversada` ya sale por outbox en la MISMA transacción que el espejo (y ahora que el contra-asiento). Su
  pacto `contratos/pactos/nucleo-financiero-garantia-transaccion-reversada.json` exige `transaccionOriginalId` y
  `transaccionReversoId`; el consumidor `garantia` tolera campos de más (`ConsumidorDeReversosKafkaTest.camposDeMas`).
**CA:** Dado un reverso ejecutado de un aporte, cuando se publica `transaccion_reversada`, entonces trae lo que `aportes`
necesita para converger sin leer la base de `nucleo` (origen y su id = la obligación, monto, moneda, contra-asiento), en
la misma transacción que billetera y mayor; y el estado intermedio de la tercera fuente queda declarado.
**DoD:** prueba de las tres fuentes en verde; prueba de pacto del productor en verde; `ci_pasos.sh` «FALLOS: ninguno»;
regresión `--rerun-tasks`.
**Alcance:** NO se toca `servicios/aportes/**` (98.1). La regla de la obligación es decisión de negocio.
**Estado:** HECHO en lo que es de este servicio; la convergencia de `aportes` queda DECISION_REQUIRED (Pablo)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | `transaccion_reversada` suma `origenTipo`, `origenId`, `monto`, `moneda` y `asientoContraId` (este último solo si hubo contra-asiento). Aditivo | el payload del outbox trae los campos y la prueba de pacto del productor pasa | `integrationTest --tests '*CUPactosDelRecargoTest' '*CU14ContraAsientoTest'` | HECHO (`evidencia/H5-tres-fuentes-y-pacto.txt`: payload con los campos; pacto productor 2/2) |
| H5.S1.M2 | Pacto actualizado (campos + ejemplo; `consumidorExige` sin cambios) | productor y consumidor (`garantia`) en verde | `integrationTest` nucleo + `test --tests '*ConsumidorDeReversosKafkaTest'` en garantia | HECHO (pacto actualizado; consumidor garantia 4/4, `H5-tres-fuentes-y-pacto.txt`) |
| H5.S1.M3 | Prueba «tres fuentes»: billetera y mayor cuadran, y el evento hacia `aportes` está en el outbox en la misma transacción, con obligación y monto | PASS | `integrationTest --tests '*CU14ContraAsientoTest'` | HECHO (`tresFuentes` PASS: billetera 800 = mayor 800/800, 0 y 0; evento con obligación, monto y contra-asiento) |
| H5.S1.M4 | Decisión de Pablo y estado intermedio (98.4) registrados en el REPORTE | REPORTE con la pregunta, las opciones y la ventana de inconsistencia | lectura + `plan_status.py` | HECHO (REPORTE H5: DECISION_REQUIRED de Pablo con 3 opciones + estado intermedio 98.4) |
| H5.S1.M5 | Cierre: `ci_pasos.sh` + regresión `--rerun-tasks` | «FALLOS: ninguno» y todo en verde | salidas en `evidencia/H5-*` | HECHO (`evidencia/H5-ci-pasos.txt` «FALLOS: ninguno» @5bf84c13; `H5-regresion-servicio-rerun.txt` 745/745) |

## H6 — Observaciones de REV-7, tercera vuelta (`claude/mvp-rev7-moneda` @ db790cca): R7-14..R7-17
**Hechos (descubrimiento):** `transaccion_billetera.asiento_contable_id` no tiene UNIQUE (`sql/10_tablas/10_billetera_custodia/transaccion_billetera.sql:14`).
`solicitud_reverso.estado` solo admite `SOLICITADA` y `EJECUTADA` (`ck_solicitud_reverso_estado`). En la base, R-AUD-06 solo
exige `asiento_reversa_id <> id`: reversar un `REVERSO` está permitido y produce el inverso del contra-asiento.
**Decisión técnica (R7-15):** si el asiento original ya tiene contra-asiento por otro camino (CU-24 directo o un evento),
CU-14 lo **adopta**: no escribe otro (R-AUD-15) y enlaza el espejo a ese contra-asiento, siempre que no esté enlazado ya a
otra transacción (R-BIL-33). Así el reverso termina `EJECUTADA` y la billetera se completa sin tocar el mayor. Se
descarta un estado `RECHAZADA`, que exigiría cambiar el esquema de `solicitud_reverso` y dejaría la billetera sin reversar.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H6.S1.M1 | R7-14 · R-BIL-33: `uq_transaccion_billetera_asiento` (único parcial sobre `asiento_contable_id`), por `Restricciones.md` → `generar_ddl.py` | un segundo enlace al mismo asiento lo rechaza la base | «rechaza por R-BIL-33» PASS | HECHO («rechaza por R-BIL-33» PASS, `H6-S1-M3-M4-dirigidas.txt`) |
| H6.S1.M2 | R7-16 · chequeo de duplicados VERIFICABLE dentro de `aplicar`: un bloque `DO` antes de cada índice único nuevo (R-AUD-15, R-BIL-33) corta con un mensaje claro y el conteo | base con duplicados → `aplicar` falla con «R-AUD-15: … duplicados»; base limpia → pasa | `psql -f aplicar.sql` en los dos casos, salida pegada | HECHO (`evidencia/H6-S1-M2-chequeo-duplicados.txt`: corta con R-AUD-15 / R-BIL-33 + conteo; limpio pasa ×2) |
| H6.S1.M3 | R7-15 · CU-14 adopta el contra-asiento existente | asiento reversado antes por CU-24 directo → CU-14 `EJECUTADA`, 1 solo contra-asiento, espejo enlazado | prueba dirigida | HECHO (adopción PASS; mutante M3 muerto por uq_asiento_contable_reversa_unica, `H4-mutantes.txt`) |
| H6.S1.M4 | R7-17 · pruebas: reversa en USD con asiento · restitución con asiento (sin espejo ni contra-asiento) · reverso de un REVERSO | 3 PASS (o razón registrada) | `integrationTest --tests '*CU14ContraAsientoTest'` | HECHO (USD, restitución con asiento y reverso de un REVERSO: 3 PASS) |
| H6.S1.M5 | Cifras citadas 195 → 196 restricciones y criterios gherkin de CU-14 | 6, 6b y 6d exit 0 | `ci_pasos.sh` | HECHO (6, 6b y 6d exit 0; cifras 195 → 196) |
| H6.S1.M6 | Cierre: `ci_pasos.sh` «FALLOS: ninguno» + regresión `--rerun-tasks` + REPORTE + aviso | todo en verde | `evidencia/H6-*` | HECHO (`evidencia/H6-ci-pasos.txt` «FALLOS: ninguno» @d42c70a6; `H6-regresion-servicio-rerun.txt` 750/750) |
