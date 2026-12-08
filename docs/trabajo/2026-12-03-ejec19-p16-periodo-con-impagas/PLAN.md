# Plan — EJEC19 · P-16: abrir el periodo N con cuotas del N-1 impagas

- Fecha: 2026-12-03 · Repos afectados: PasanakuBackend · Rama: `claude/mvp-ejec19-p16-periodo-con-impagas`
  (desde `origin/claude/nice-mayer-29szbv` `85c3d8e1f`)
- Predecesor: EJEC8 (`docs/trabajo/2026-12-01-ejec8-apertura-periodo/`), REV-8 R8-04 (`origin/claude/mvp-rev8-apertura-periodo`,
  `docs/trabajo/2026-12-01-rev8-apertura-periodo/INFORME.md:175`).
- Decisión de Pablo **P-16** (2026-12-03): «se puede abrir el periodo N con cuotas del N-1 impagas; la cuota impaga pasa a
  EN_MORA y sigue el debido proceso».
- Resultado observable: cuando `aportes` recibe `grupos.periodo_abierto` del periodo N, en la MISMA transacción que genera
  las cuotas de N, cada cuota `APORTE_PERIODICO` de un periodo anterior del grupo, con la gracia vencida y todavía
  `PENDIENTE`/`PAGADO_PARCIAL`, pasa a `EN_MORA` una sola vez, deja rastro en `comun.bitacora_evento` y publica por outbox
  `aportes.cuota_en_mora` (el insumo del expediente de CU-25, con origen `AUTOMATICO_VENCIMIENTO`). No toca importes ni el mayor.
- Kill-test: abrir el periodo 2 de un grupo con una cuota del periodo 1 vencida e impaga y consultar
  `SELECT estado FROM aportes.obligacion_aporte WHERE id = <cuota1>`: si dice `PENDIENTE`, no está hecho.

## Hallazgos (descubrimiento, fase 1)

- **La apertura NO vive en `aportes`**: el `UPDATE grupos.periodo → ABIERTO` es de `servicios/grupos`
  (`AperturaDePeriodos` + `CalendarioDelGrupoRepositorio`), que publica `grupos.periodo_abierto` por outbox. `grupos` no
  conoce cuotas ni pagos (98.1), así que hoy abre N sin mirar N-1 (R8-04, evidencia `v5-n-1-impago.txt` de REV-8). P-16 dice
  que eso es correcto: **no hay cambio en `grupos`**.
- En `aportes` el evento lo consume `ConsumidorDePeriodoAbiertoKafka` → `CU21AbrirCuotaDelPeriodo.procesar` (marca
  `evento_consumido` + `GenerarObligacionesDelPeriodo.generarDesde` en una transacción).
- **Nadie escribe `EN_MORA` por vencimiento hoy**: solo CU-14 y la compensación (`SaldoDeLaObligacion.estadoSegunSaldo`)
  ponen `EN_MORA` al revertir un pago. `RecargosDeMoraDiarios` genera recargos sobre `PENDIENTE/PAGADO_PARCIAL/EN_MORA`
  vencidas pero **no cambia el estado** de la cuota. Definición de «vencida» del código: `fecha_fin_gracia < reloj.hoy()`
  (`CU14RevertirAporte.java:166`, `ObligacionRepositorio.vencidasSinRecargo`).
- **El expediente vive en `garantia`** (`CU25DeclararIncumplimiento`, `POST` con `@Permiso("GRUPO_ADMINISTRAR")`): nace
  `NOTIFICADO` con su plazo de descargo (`PlazoDeDescargo`), exige evidencia, un expediente por obligación (idempotente por
  `obligacionId`). El catálogo `origen_deteccion` ya admite `AUTOMATICO_VENCIMIENTO`
  (`sql/10_tablas/08_garantia_incumplimiento/registro_incumplimiento.sql:41`). No existe consumidor automático en `garantia`;
  `aportes` no puede escribir la base de `garantia` (98.1). El mecanismo existente para «alimentar» el expediente es: el
  estado `EN_MORA` visible (`EstadoDelParticipanteRepositorio`, `obligaciones_en_mora`) + un hecho publicado por outbox.
- Rastro: `AuditoriaRepositorio.registrar` sobre `comun.bitacora_evento` (patrón de CU-14, actor `SISTEMA`).

## Alcance

- IN: `servicios/aportes` — `CU21AbrirCuotaDelPeriodo` (llamada), clases nuevas `MoraDeCuotasVencidas` (aplicación) y
  `MoraAlAbrirRepositorio` (UPDATE con precondición; separado de `ObligacionRepositorio` por el barrido de 300 líneas),
  los criterios gherkin de `docs/CasosDeUso/CU-21 …md`, tests de integración nuevos, README de `aportes` (evento nuevo), este
  directorio.
- OUT: `servicios/grupos` (sin cambio: P-16 dice que la apertura procede), `servicios/garantia` (consumidor automático del
  expediente: ver ambigüedad A1), infraestructura/pasarela (EJEC-18), `sql/**` (no hace falta columna nueva), importes, mayor,
  recargos, el endpoint de operaciones `POST /aportes/periodos/{id}/obligaciones` (no es «la apertura»; ver A3).
- **Sin endpoint nuevo** (nada para la sesión de Kong).
- Ambigüedades registradas:
  - **A1 (DECISION_REQUIRED, Pablo)**: ¿el expediente CU-25 se abre SOLO (consumidor en `garantia` con actor sistema y
    origen `AUTOMATICO_VENCIMIENTO`) o lo declara el organizador con su evidencia? 91.4 dice «el sistema no castiga solo» y
    CU-25 exige evidencia y un `usuarioId` que `aportes` no tiene (solo `participanteId`). Supuesto: `aportes` publica
    `aportes.cuota_en_mora` (contrato listo para el consumidor) y no se crea nada en `garantia`.
  - **A2 (supuesto)**: «cuotas del N-1» se implementa como «cuotas `APORTE_PERIODICO` del grupo de periodos distintos de N con
    vencimiento anterior al de N y gracia vencida». Cubre N-1 y también una N-2 que hubiera quedado `PENDIENTE`. Confirmar con
    Pablo si debe ser solo N-1.
  - **A3 (supuesto)**: una cuota del N-1 cuya gracia todavía NO venció al abrir N queda `PENDIENTE` (no está vencida). Nadie
    la pasa a `EN_MORA` después: no hay trabajo de vencimiento. Se registra como deuda, no se construye.
  - **A4**: grupo `CONFORMADO` sin turnos: `grupos` decide si emite el evento; `aportes` no ve el estado del grupo. Se anota qué
    pasa con un test del lado de `aportes`.

## H1 — P-16: la apertura de N pasa a EN_MORA las cuotas anteriores vencidas e impagas
**CA:** Dado un grupo con cuotas del periodo 1 vencidas e impagas, cuando `aportes` procesa la apertura del periodo 2,
entonces las cuotas de 2 se generan, cada cuota impaga vencida de 1 queda `EN_MORA` con una fila de bitácora y un
`aportes.cuota_en_mora`, las pagadas no cambian, y repetir o reintentar la apertura (o dos a la vez) no duplica nada.
**DoD:** dirigidos verdes contra Postgres real con `svc_aportes`; regresión `aportes` (test, integrationTest, webTest,
testBarrido, check) verde; `sql/aplicar.sql` ×2 exit 0; `ci_pasos.sh` 15/15; `git merge-tree` limpio contra nice-mayer.
**Estado:** A MEDIAS — 8/8 microtareas HECHO a nivel TESTED; falta el ejercicio en el stack real (Kafka) y el consumidor del expediente (A1, DECISION_REQUIRED)

### H1.S1 — Descubrimiento con test (comportamiento de hoy)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Test `CU21P16PeriodoConImpagasTest.impagaVencidaPasaAEnMora` (el filtro de `integrationTest` exige `CU*Test`) en HEAD sin cambio | En HEAD la cuota impaga vencida de 1 sigue `PENDIENTE` tras abrir 2 (rojo) | `./gradlew :servicios:aportes:integrationTest --tests '*P16*'` → FAILED con `PENDIENTE` (`evidencia/m1-rojo.txt`) | HECHO (expected "EN_MORA" but was "PENDIENTE") |

### H1.S2 — Implementación
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `ObligacionRepositorio.pasarAMoraLasVencidas` (UPDATE … WHERE estado IN (PENDIENTE,PAGADO_PARCIAL) AND gracia < hoy … RETURNING) + `MoraDeCuotasVencidas` (bitácora + outbox; `Salida` suma `enMora`) + llamada en `CU21AbrirCuotaDelPeriodo.procesar` | Compila y el test de M1 pasa | `./gradlew :servicios:aportes:integrationTest --tests '*P16*' --tests '*CU21CuotaDelPeriodo*'` → BUILD SUCCESSFUL | HECHO (`evidencia/dirigidos-1.txt`: P16 11/11, CU21CuotaDelPeriodo 5/5) |

### H1.S3 — Tests de los casos pedidos (tres niveles)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Casos: todos al día · una impaga · todas impagas · parcial · gracia no vencida (límite) · reintento mismo evento · reapertura con otro event_id · dos aperturas concurrentes · grupo sin turnos/periodo inválido | Todos verdes; cada uno afirma estado, bitácora y eventos `cuota_en_mora` | `./gradlew :servicios:aportes:integrationTest --tests '*P16*'` → BUILD SUCCESSFUL | HECHO (`evidencia/dirigidos-1.txt`, 11 tests, 0 fallos) |

### H1.S4 — Regresión y gates
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | Regresión `aportes` | 0 fallos | `./gradlew --continue --rerun-tasks :servicios:aportes:{test,integrationTest,webTest,testBarrido,check}` → BUILD SUCCESSFUL | HECHO (95+240+121+4, 0 fallos; `evidencia/regresion-aportes.txt`) |
| H1.S4.M2 | Esquema ×2 | `sql/aplicar.sql` exit 0 dos veces sobre la misma base | `psql -f sql/aplicar.sql` ×2 (`evidencia/esquema-x2.txt`) | HECHO (exit=0 ×2) |
| H1.S4.M3 | `ci_pasos.sh` | 15/15 `FALLOS: ninguno` | `bash docs/trabajo/2026-12-01-ejec8-apertura-periodo/evidencia/ci_pasos.sh` | HECHO (15 `exit=0`, `FALLOS: ninguno`; `evidencia/ci-pasos.txt`) |
| H1.S4.M4 | Merge limpio | sin conflictos contra nice-mayer | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` → exit 0 | HECHO (`evidencia/merge-tree.txt`) |
| H1.S4.M5 | README de aportes + REPORTE | evento documentado | `grep -n cuota_en_mora servicios/aportes/README.md` | HECHO |

## H2 — Correcciones de REV-19 (`origin/claude/mvp-rev19-p16`, INFORME FAIL: 1 Alta · 1 Media · 4 Baja)
**CA:** Dado un grupo creado por `grupos` (gracia 3 días) con la cuota de un periodo impaga, cuando pasa el día siguiente a su
fin de gracia, entonces la cuota pasa a `EN_MORA` ese día —sin depender de que se abra otro periodo, también la del último—,
una sola vez, con rastro y `aportes.cuota_en_mora`; y ese hecho abre en `garantia` el expediente de CU-25 con origen
`AUTOMATICO_VENCIMIENTO` y su plazo de descargo, una sola vez por cuota, sin sanción automática.
**DoD:** dirigidos rojos antes / verdes después (salida pegada); regresión `aportes` y `garantia` `--rerun-tasks` 0 fallos;
`testBarrido`; `sql/aplicar.sql` ×2; `ci_pasos.sh` 15/15; `git merge-tree` limpio contra nice-mayer.
**Estado:** A MEDIAS — 11/12 HECHO a nivel TESTED; H2.S2.M4 (titular real desde `grupos`) TODO: el expediente automático queda apagado por omisión

Decisiones de esta etapa (registradas):
- **R19-01**: el disparador real es el **vencimiento de la gracia**: trabajo diario (ShedLock, como recargos) que llama a la
  misma transición para TODAS las cuotas `APORTE_PERIODICO` con `fecha_fin_gracia < hoy`. Se conserva el gancho de la
  apertura (inocuo: la precondición en la escritura deja una sola transición). Esto vuelve irrelevante R19-06: el endpoint
  operativo genera cuotas de N y el trabajo diario pasa a mora lo vencido sin importar por qué camino nació.
- **A1 se retira como DECISION_REQUIRED** (R19-02): CU-25 ya define al sistema como detector y P-16 pide «sigue el debido
  proceso». El expediente se abre solo, `NOTIFICADO` con su plazo (el único estado de apertura que CU-25 implementa);
  ninguna sanción, cobertura ni reputación se ejecuta sin el resto del proceso (91.4).
- **A3 se cierra**: ya no queda cuota vencida sin pasar a mora.
- **Titular del participante**: el expediente exige `usuario_id` (NOT NULL, FK a `identidad.usuario`) y ni `aportes` ni
  `garantia` lo conocen; lo afirma `grupos`, que no expone la operación. Regla 65: puerto `TitularDelParticipante`,
  simulado en tres niveles; consumidor apagado por omisión (`aportaya.garantia.expediente-automatico.habilitado=false`).
- **Actor sistema en CU-25**: `declarar` con contexto de sistema deja `reportado_por`/`aportada_por`/`ejecutado_por` vacíos
  (nullable) y `es_automatico = true`; el camino del organizador no cambia.

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Rojo R19-01: adoptar `CU21R19RevisionP16Test` y reescribir la caracterización como criterio (vencimiento diario con calendario real, último periodo) | Con el trabajo diario sin implementar, la cuota sigue `PENDIENTE` → FAIL | `./gradlew :servicios:aportes:integrationTest --tests '*CU21R19*'` → FAILED `was "PENDIENTE"` (`evidencia/h2-m1-rojo.txt`) | HECHO (3 de 5 FAILED `expected: 1 but was: 0`; las 2 PASS de la revisora siguen verdes) |
| H2.S1.M2 | Verde R19-01 + R19-03: `MoraPorVencimiento` (UPDATE global con precondición, `FOR NO KEY UPDATE`) + trabajo diario `MoraPorVencimientoDiaria` | Los dirigidos R19 y P16 pasan | `./gradlew :servicios:aportes:integrationTest --tests '*CU21R19*' --tests '*P16*'` → BUILD SUCCESSFUL (`evidencia/h2-m2-verde.txt`) | HECHO (R19 5/5, P16 6+5, Arranque 3, RecargosDiarios 3; 0 fallos) |
| H2.S1.M3 | Criterios gherkin nuevos en CU-21 y fila del evento corregida | `verificar_criterios.py --servicio aportes` sin faltantes | `python3 scripts/verificar_criterios.py --servicio aportes` → exit 0 | HECHO («Sin divergencias entre la boveda y el codigo.») |
| H2.S2.M1 | R19-05: pacto `aportes-garantia-cuota-en-mora.json` + prueba del productor | El productor emite al menos los campos del pacto | `./gradlew :servicios:aportes:integrationTest --tests '*Pacto*Mora*'` → PASS | HECHO (`CU21PactoCuotaEnMoraTest` 1/1; `evidencia/h2-r1905-pacto.txt`) |
| H2.S2.M2 | Rojo R19-02: prueba de `garantia` que procesa `cuota_en_mora` y espera expediente | Sin consumidor → FAIL | `./gradlew :servicios:garantia:integrationTest --tests '*CuotaEnMora*'` → FAILED (`evidencia/h2-r1902-rojo.txt`) | HECHO (5/6 FAILED: `fk_registro_incumplimiento_reportado_por` — el sistema como declarante rompía la FK; `evidencia/h2-r1902-rojo.txt`) |
| H2.S2.M3 | Verde R19-02: consumidor + caso de uso en `garantia` que abre el expediente CU-25 (origen `AUTOMATICO_VENCIMIENTO`), idempotente (evento y obligación), tres niveles (correcto, límite: duplicado/otro event_id, inválido: payload sin campos / titular no resuelto) | Dirigidos verdes | `./gradlew :servicios:garantia:integrationTest --tests '*CuotaEnMora*'` → PASS (`evidencia/h2-r1902-verde.txt`) | HECHO contra doble del titular (CU25ExpedienteAutomatico 6/6, consumidor 12/12, CU25* 27/27; `evidencia/h2-r1902-verde.txt`) |
| H2.S2.M4 | Adaptador real de `TitularDelParticipante` (participante → usuario) contra una operación de `grupos` y encendido de `aportaya.garantia.expediente-automatico.habilitado` | Con `grupos` real, la cuota en mora abre el expediente sin doble | Pacto consumidor + prueba contra `grupos` real + arranque con la propiedad en `true` | HECHO — ejecutado en H4 (EJEC-19d): ya no hay doble del titular; ver H4.S2.M2 |
| H2.S3.M1 | Regresión `aportes` `--rerun-tasks` | 0 fallos | `./gradlew --continue --rerun-tasks :servicios:aportes:{test,integrationTest,webTest,testBarrido,check}` | HECHO (95 · 247 · 121 · 4, 0 fallos; `evidencia/h2-regresion.txt`) |
| H2.S3.M2 | Regresión `garantia` `--rerun-tasks` | 0 fallos | `./gradlew --continue --rerun-tasks :servicios:garantia:{test,integrationTest,check}` (+ tareas que existan) | HECHO (test 53 · integrationTest 114 · webTest 55 · testBarrido 2, 0 fallos; `evidencia/h2-regresion.txt`) |
| H2.S3.M3 | Esquema ×2 | exit 0 ×2 | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` ×2 | HECHO (exit=0 ×2; `evidencia/h2-esquema-x2.txt`; sin cambios en `sql/`) |
| H2.S3.M4 | `ci_pasos.sh` | 15/15 | `bash docs/trabajo/2026-12-01-ejec8-apertura-periodo/evidencia/ci_pasos.sh` | HECHO (15 × exit=0, `FALLOS: ninguno`, tras agregar `EXPEDIENTE_AUTOMATICO_HABILITADO` al generador de Compose; `evidencia/h2-ci-pasos.txt`) |
| H2.S3.M5 | Merge limpio | exit 0 | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` | HECHO (exit=0 contra nice-mayer `b54455d7e`; `evidencia/h2-merge-tree.txt`) |

## H3 — Correcciones de la segunda pasada de REV-19 (INFORME FAIL: 0 Alta · 1 Media · 4 Baja)

Fuente: `git show origin/claude/mvp-rev19-p16:docs/trabajo/2026-12-03-rev19-p16/INFORME.md` (segunda pasada).

**Hallazgo (lectura, fase 1):** `SaldoDeLaObligacion.estadoSegunSaldo(…, vencida=true)` devuelve `EN_MORA`, y cuatro casos de
uso lo escriben directamente sin pasar por `MoraDeCuotasVencidas`: `CU21CobrarAporte.acreditar` (pago parcial),
`CU14RevertirAporte.procesar` (reversa), `CU19ReembolsarPago.aprobar` (reembolso) y `CU21CompensarAporte.procesar`
(aporte no aplicado). Como el trabajo diario solo toma `PENDIENTE`/`PAGADO_PARCIAL`, esas cuotas nunca emiten
`aportes.cuota_en_mora` (R19-07).

**Diseño (un único punto de transición):** los cuatro caminos escriben el estado *sin mora* (`PENDIENTE`/`PAGADO_PARCIAL`/
`PAGADO`) y llaman a `MoraDeCuotasVencidas.alMoverElSaldo(dsl, obligacionId, …)`, que hace la MISMA transición que el
trabajo diario y la apertura (`UPDATE … SET estado='EN_MORA'` con la precondición en la escritura, ahora por id) en la misma
transacción. El rastro y el aviso salen de un solo método (`registrar`) y **una sola vez por cuota en toda su vida**: la
marca `INSERT … ON CONFLICT DO NOTHING` en `aportes.evento_consumido` con clave estable
`UUID.nameUUIDFromBytes("aportes.cuota_en_mora:" + obligacionId)` (índice único real, regla 91.2.4; sin cambio de esquema,
mismo mecanismo que `CU14RevertirAporte.porOriginal`). Solo `APORTE_PERIODICO` avisa (igual que el trabajo diario); un
`RECARGO_MORA` vencido sigue quedando `EN_MORA` como hoy, sin aviso.

**CA:** Dada una cuota `APORTE_PERIODICO` con la gracia vencida, cuando cualquiera de los cuatro caminos (o el trabajo diario,
o la apertura) la deja impaga, entonces queda `EN_MORA` y existe exactamente UN `aportes.cuota_en_mora` para ella, emitido en
la misma transacción; si dos caminos la tocan, sigue habiendo uno; si la publicación falla, no queda ni el movimiento, ni la
mora, ni la marca, ni el aviso.
**DoD:** dirigidos rojo→verde · regresión `aportes` `--rerun-tasks` (test, webTest, integrationTest, contractTest, sagaTest)
· testBarrido · esquema ×2 · `ci_pasos.sh` 15/15 · `git merge-tree` limpio contra nice-mayer.
**Estado:** HECHO (TESTED; ver REPORTE: sin stack real con Kafka)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Rojo R19-07: `CU21R19MoraPorOtrosCaminosTest` (adopta las dos de la revisora como criterio + reembolso + compensación; límite: dos caminos sobre la misma cuota y pago parcial de una cuota ya avisada → UN aviso; inválido: la publicación falla → rollback total) | Con el código de hoy los 4 caminos dejan 0 avisos → FAIL | `./gradlew :servicios:aportes:integrationTest --tests '*CU21R19MoraPorOtrosCaminos*'` → FAILED (`evidencia/h3-m1-rojo.txt`) | HECHO (5 de 8 FAILED `expected: 1 but was: 0` en reversa, parcial, reembolso, compensacion y dos parciales; los 3 controles pasan: hoy el vencimiento+reversa ya deja 1 aviso por el diario) |
| H3.S1.M2 | Verde R19-07: `MoraDeCuotasVencidas.alMoverElSaldo` + marca estable por cuota en `registrar` + los 4 caminos escriben el estado sin mora y llaman al punto único | Dirigidos R19-07, R19, P16, CU14/CU19/CU21 en verde | `./gradlew :servicios:aportes:integrationTest --tests '*CU21R19*' --tests '*P16*' --tests '*CU14*' --tests '*CU19*' --tests '*CU21Compensa*' --tests '*CU21ZonaHoraria*'` → BUILD SUCCESSFUL (`evidencia/h3-m2-verde.txt`) | HECHO (100 tests, 0 fallos: R19-07 8/8, rollback 2/2, R19 revisora 5/5, P16, CU14, CU19, CU21Compensa, CU21ZonaHoraria) |
| H3.S1.M3 | Pacto (`disparador` admite los 4 nuevos, «una vez por cuota»), README de aportes y criterios gherkin de CU-21 | Prueba del pacto verde; verificador sin divergencias | `./gradlew :servicios:aportes:integrationTest --tests '*Pacto*Mora*'` + `python3 scripts/verificar_criterios.py --servicio aportes` → exit 0 | HECHO (BUILD SUCCESSFUL; «Sin divergencias»; 10 escenarios gherkin nuevos en CU-21 = los 10 `@DisplayName` de R19-07; `evidencia/h3-m3-pacto-criterios.txt`) |
| H3.S1.M4 | (Descubierta en la regresion: `testBarrido` FAIL, `CU19ReembolsarPago.java 308 lineas (limite 300)`; ya estaba en 299.) Separar «quitar un pago de la cuota y delegar la mora» en `DevolucionDeUnPago`, usada por CU-19 y la compensacion (las dos copias iguales) | CU-19 bajo 300 lineas sin cambiar comportamiento | `./gradlew --rerun-tasks :servicios:aportes:testBarrido` → 4/4 + dirigidos de H3.S1.M2 verdes | HECHO (CU-19 297 lineas; testBarrido 4/4, dirigidos 100/100; `evidencia/h3-m4-barrido-y-dirigidos.txt`) |
| H3.S2.M1 | Baja R19-02r: el listener `garantia-cuotas-en-mora` arranca en `earliest` (`@KafkaListener(properties = "auto.offset.reset=earliest")`) | Prueba unitaria que lee la anotación | `./gradlew :servicios:garantia:test --tests '*ConsumidorDeCuotasEnMora*'` → PASS | HECHO (rojo `Expecting String[] to contain` → verde 13/13; `evidencia/h3-r1902r-rojo.txt`, `h3-r1902r-verde.txt`) |
| H3.S3.M1 | Regresión `aportes` `--rerun-tasks` | 0 fallos | `./gradlew --continue --rerun-tasks :servicios:aportes:{test,webTest,integrationTest,contractTest,sagaTest,testBarrido}` (las que existan) | HECHO (95 · 121 · 257 · 4; contractTest y sagaTest NO-SOURCE; 0 fallos; `evidencia/h3-regresion.txt`; las 2 clases R19-07 re-ejecutadas tras el SQL en bloques de texto: 10/10 + barrido 4/4, `evidencia/h3-sql-texto.txt`) |
| H3.S3.M2 | Regresión `garantia` (por H3.S2.M1) | 0 fallos | `./gradlew --continue --rerun-tasks :servicios:garantia:{test,integrationTest}` | HECHO (test 54 · webTest 55 · integrationTest 114 · testBarrido 2, 0 fallos; `evidencia/h3-regresion.txt`) |
| H3.S3.M3 | Esquema ×2 | exit 0 ×2 | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` ×2 | HECHO (exit=0 ×2; sin cambios en `sql/`; `evidencia/h3-esquema-x2.txt`) |
| H3.S3.M4 | `ci_pasos.sh` | 15/15 | `bash docs/trabajo/2026-12-01-ejec8-apertura-periodo/evidencia/ci_pasos.sh` | HECHO (15 × exit=0, `FALLOS: ninguno`, tras corregir el SQL concatenado de las pruebas nuevas que `verificar_seguridad.py` marco; `evidencia/h3-ci-pasos.txt`) |
| H3.S3.M5 | Merge limpio | exit 0 | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` | HECHO (exit=0 contra nice-mayer `53d7c5f6b`; `evidencia/h3-merge-tree.txt`) |

Bajas que **no** se tocan en H3 (no baratas o no son de ejecución): R19-04 (de `grupos`, REV-8 pregunta 2), R19-08
(DECISION_REQUIRED de Pablo: relajar la precondición 3 de CU-25 o esperar el último aviso de CU-81), R19-09 (lotes por grupo
+ último éxito visible: rediseño del trabajo diario, se registra como deuda).

## H4 — Titular real del participante desde `grupos` (cierra H2.S2.M4, EJEC-19d)
**Resultado observable:** con `grupos` real, una cuota en mora abre el expediente automático (CU-25) en `garantia` sin doble
y con `aportaya.garantia.expediente-automatico.habilitado=true`.
**Alcance IN:** `servicios/grupos`, `servicios/garantia`, sus contratos y esta carpeta. **OUT:** el resto.
**Ambigüedad registrada:** el permiso de servicio que usa `garantia` es `SERVICIO_GARANTIA` (ya existe en el seeder, no se crea otro);
confirmar con Seguridad que `grupos` puede aceptarlo (a Pablo).
**CA:** Dado un participante existente en `grupos`, cuando `garantia` pregunta su titular, entonces recibe solo el `usuarioId`; si no existe,
404 del contrato; si `grupos` está caído, `garantia` no abre nada y el broker reintenta (sin doble expediente al volver).
**DoD:** dirigidos de `grupos` y `garantia` en verde (salida pegada), prueba contra `grupos` real, generadores sin diff ajeno,
`verificar_seguridad.py`, `verificar_boveda.py`, `gradle check` de ambos.
**Estado:** HECHO a nivel TESTED (contra el proceso real de `grupos`; sin Kafka real, ver REPORTE)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | BUSCAR (96.1): ¿`grupos` ya expone participante→usuario? | Hay ruta/operación o se confirma que no | `grep -rn` sobre `grupos.yaml` y controladores | HECHO (no existe: solo `listarMisParticipaciones` —lo propio— y `consultarActividad`/`resolverAlias`, que no sirven) |
| H4.S1.M2 | `grupos`: operación de lectura `GET /grupos/participantes/{participanteId}/titular` (`consultarTitularDelParticipante`), solo `SERVICIO_GARANTIA`, respuesta `{participanteId, usuarioId}`, 404 si no existe; `grupos.yaml` 2.1.0 | Servicio responde 200/404/403/401 | `./gradlew :servicios:grupos:webTest --tests '*TitularDelParticipante*'` → PASS | HECHO (8/8; `evidencia/h4-s1m2-web.txt`) |
| H4.S1.M3 | `grupos`: prueba del productor contra Postgres real (existente, inexistente, no ACTIVO igual se resuelve, rol de sistema sin fuga) + matriz de autorización (`PoliticaDeAcceso`) y catálogos regenerados | PASS y generadores sin diff ajeno | `./gradlew :servicios:grupos:integrationTest --tests '*Titular*'` + `scripts/generar_catalogo_operaciones.py` | HECHO (3/3 con `svc_grupos`; mutación sin rol de sistema → 2/3 rojo; catálogos +1 operación; `evidencia/h4-s1m3-*.txt`) |
| H4.S2.M1 | `garantia`: adaptador `TitularDelParticipantePorHttp` (timeout, circuito, sin reintento, credencial de servicio, fallback vacío) + pacto `garantia-grupos-titular-del-participante.json` | Tres niveles contra servidor HTTP local real: correcto, límite (404, circuito abierto), inválido (500, cuerpo ilegible, sin credencial) | `./gradlew :servicios:garantia:test --tests '*TitularDelParticipantePorHttp*'` → PASS | HECHO (10/10; `evidencia/h4-s2m1-adaptador.txt`) |
| H4.S2.M2 | `garantia` contra `grupos` REAL (arranque real del controlador y la base de `grupos`) en tres niveles; `grupos` caído → sin expediente ni doble | PASS | prueba de integración con ambos servicios | HECHO (`CU25TitularContraGruposRealTest` 5/5 contra el bootJar REAL de grupos; `evidencia/h4-s2m2-grupos-real.txt`) |
| H4.S3.M1 | Propiedad en `true` donde corresponde (`application.yml`/compose) y arranque verificado | `garantia` arranca con el bean | `ArranqueTest` con la propiedad `true` → PASS | HECHO (2/2; encontró y corrigió que la clave del yml no coincidía con la del código; `evidencia/h4-s3m1-arranque.txt`) |
| H4.S3.M2 | Gates: generadores, `verificar_seguridad.py`, `verificar_boveda.py`, `gradle check` grupos y garantia | exit 0 | los comandos del DoD de H4 | HECHO (`check` grupos y garantia verdes, `verificar_seguridad` y `verificar_boveda` OK, generadores solo con la operación nueva; `evidencia/h4-s3m2-gates.txt`) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Consumidor en `garantia` inexistente (A1) | El expediente no se abre solo | Evento publicado y documentado; DECISION_REQUIRED a Pablo |
| Cuotas que vencen después de abrir N quedan `PENDIENTE` (A3) | Mora no visible hasta otro evento | Registrado como deuda |
| Docker Hub 429 | Testcontainers no arranca | `mirror.gcr.io` |
