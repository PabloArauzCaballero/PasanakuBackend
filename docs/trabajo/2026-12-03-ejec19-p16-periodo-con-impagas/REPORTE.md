> **AVANCE: 37 / 37 — 100 %.** EJEC-19d: **titular real del participante desde `grupos` (TESTED, contra el proceso real de `grupos`)** — `grupos` expone `consultarTitularDelParticipante` (solo `SERVICIO_GARANTIA`, respuesta mínima), `garantia` lo consume con `TitularDelParticipantePorHttp` (timeout, circuito, sin reintento) y el expediente automático de CU-25 queda **ENCENDIDO** (`true` por omisión). Corregido de paso: la clave del `application.yml` no coincidía con la que lee el código, así que la variable de entorno nunca lo habría encendido. `check` de `grupos` y `garantia` verdes. **No VERIFIED**: sin Kafka real ni traza con `correlationId` entre servicios.

# Reporte — EJEC19 · P-16: abrir el periodo N con cuotas del N-1 impagas

- Fecha: 2026-12-03 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec19-p16-periodo-con-impagas` (desde nice-mayer `85c3d8e1f`)
- Decisión de origen: **P-16** (Pablo, 2026-12-03) sobre REV-8 R8-04.
- Peldaño de evidencia (regla 30), por área:
  - `servicios/aportes` (mora al abrir): **TESTED** — dirigidos contra Postgres 16 real (Testcontainers) con el rol
    `svc_aportes`, rojo antes y verde después, regresión completa del módulo en verde.
  - Integración con `garantia` (expediente): **UNKNOWN / no construida** (A1).
  - EJEC-19c, R19-07 (`aportes`) y R19-02r (`garantia`): **TESTED** — rojo antes, verde después, regresión en verde.
  - EJEC-19d, titular real (`grupos` + `garantia`): **TESTED** — `grupos` real (bootJar en proceso aparte, firma de token verificada) preguntado por el adaptador real de `garantia`; caída de `grupos` ejercitada de verdad; sin Kafka real.
  - Peldaño del trabajo: **TESTED** (el más bajo en alcance).

## Qué hace ahora el sistema

1. `grupos` abre el periodo N como antes (sin cambio: P-16 dice que la apertura procede) y publica `grupos.periodo_abierto`.
2. `aportes` (`ConsumidorDePeriodoAbiertoKafka` → `CU21AbrirCuotaDelPeriodo.procesar`), en **una sola transacción**:
   marca el evento consumido, genera las cuotas de N y llama a `MoraDeCuotasVencidas.alAbrir`.
3. `MoraAlAbrirRepositorio.pasarAMoraLasVencidas`: `WITH objetivo AS (SELECT … ORDER BY id FOR UPDATE) UPDATE … SET
   estado='EN_MORA' … WHERE estado IN ('PENDIENTE','PAGADO_PARCIAL') AND fecha_fin_gracia < hoy RETURNING …` sobre cuotas
   `APORTE_PERIODICO` del mismo grupo, de otro periodo, con vencimiento anterior al de N y saldo > 0. **Precondición en la
   escritura**; no toca importes (`monto_*` y `saldo_pendiente` intactos, probado).
4. Por cada cuota que cambió: fila `CAMBIO_ESTADO` en `comun.bitacora_evento` (actor `SISTEMA`) y evento outbox
   `aportes.cuota_en_mora` con `obligacionId, grupoId, periodoId, cupoId, participanteId, periodoAbiertoId, montoPendiente,
   moneda, diasMora, origenDeteccion=AUTOMATICO_VENCIMIENTO`.
5. **No sanciona** (91.4): sin recargo nuevo, sin restricción, sin expediente automático. El estado `EN_MORA` ya lo cuentan
   `EstadoDelParticipanteRepositorio` (`obligaciones_en_mora`) y el trabajo de recargos existente.

**Endpoint nuevo: ninguno** (nada para la sesión de Kong).

## EJEC-19d — titular real del participante desde `grupos` (H4 del PLAN, cierra H2.S2.M4)

Rama `claude/ejec19-titular-participante` (desde `origin/dev`), PR a `dev`. Búsqueda previa (96.1): `grupos` no exponía
participante → usuario (solo `listarMisParticipaciones`, lo propio, y `consultarActividad`/`resolverAlias`, que no sirven).

- **`grupos` 2.1.0 (compatible)** · `GET /grupos/participantes/{participanteId}/titular` (`consultarTitularDelParticipante`):
  `@Permiso("SERVICIO_GARANTIA")` (existe en el seeder), respuesta `{participanteId, usuarioId}` con
  `additionalProperties: false`, 404 sin cuerpo si no existe. Se lee con rol de sistema (la política de fila deja ver solo lo
  propio); sin esto 2 de 3 pruebas fallan (`evidencia/h4-s1m3-mutacion-sin-rol-sistema.txt`).
- **`garantia`** · `TitularDelParticipantePorHttp`: credencial de servicio, cliente con tiempo máximo de la plataforma,
  `ClienteConCircuito` (10 llamadas / 50 % / 30 s), SIN reintento propio (lo hace el broker), todo lo que no sea un 200 de ESE
  participante → vacío → `TitularNoResuelto` → el aviso se reintenta. Pacto `contratos/pactos/garantia-grupos-titular-del-participante.json`.
- **Encendido** · `aportaya.garantia.expediente-automatico.habilitado` = `true` por omisión (yml), en el generador de compose y
  en `docker-compose.coolify.yml` (regenerado; solo cambia esa línea y `URL_GRUPOS` de garantia, derivada). Apagable con
  `EXPEDIENTE_AUTOMATICO_HABILITADO=false`.

### Evidencia 98.8 (cambio que cruza servicios)
1. **Saltos**: aportes →(outbox/Kafka `aportes.cuota_en_mora`)→ garantia →(HTTP, servicio)→ grupos. Un solo salto síncrono.
2. **Contrato**: productor `TitularDelParticipanteWebTest` 8/8 + `TitularDelParticipanteRepositorioTest` 3/3 (Postgres real, `svc_grupos`);
   consumidor `TitularDelParticipantePorHttpTest` 10/10 (incluye comparación con el OpenAPI real de grupos). Salidas en `evidencia/h4-*.txt`.
3. **Duplicado**: `CU25TitularContraGruposRealTest#sinDobleExpediente` — mismo `event_id` → `DUPLICADO`, otro `event_id` →
   `YA_EXISTIA`; un solo expediente (`evidencia/h4-s2m2-grupos-real.txt`).
4. **Caída del dependido**: `…#gruposCaido` apaga el proceso real de `grupos`: `TitularNoResuelto`, 0 expedientes; al volver,
   el mismo aviso abre UNO. (Apagar el proceso, no mockearlo.)
5. **Traza `correlationId`**: NO ejercitada (ver No cubierto).
6. **Inconsistente si falla en el medio**: nada se escribe sin titular; el aviso queda en el broker hasta que `grupos` responda.

Dinero (91): el cambio no calcula ni mueve importes; el expediente no sanciona (91.4). Seguridad (90.6): amenaza = un servicio o
persona que pregunta el usuario de un participante ajeno (BOLA/BFLA) · control `@Permiso("SERVICIO_GARANTIA")` en
`RutasAOtrosServicios` + respuesta mínima · test `autorizacionDeGrupos` (403 otro permiso, 401 sin token, 401 clave ajena, 401 payload
alterado, sin fuga del usuario) · riesgo residual: la cuenta de servicio de garantia debe existir en cada entorno.

## EJEC-19c — R19-07 y R19-02r (H3 del PLAN, segunda pasada de REV-19)

**Qué cambió (observable).** Antes, cuatro casos de uso escribían `EN_MORA` directamente (`estadoSegunSaldo(…, vencida)`) y
no avisaban; como el trabajo diario solo toma `PENDIENTE`/`PAGADO_PARCIAL`, esas cuotas quedaban en mora **para siempre sin
expediente**. Ahora:
- `CU21CobrarAporte`, `CU14RevertirAporte`, `CU19ReembolsarPago` y `CU21CompensarAporte` escriben el estado **sin mora**
  (`SaldoDeLaObligacion.estadoSinMora`) y delegan en `MoraDeCuotasVencidas.alMoverElSaldo`, que hace la misma transición que
  el trabajo diario (`UPDATE … SET estado='EN_MORA'` con la precondición en la escritura, ahora por id:
  `MoraAlAbrirRepositorio.pasarAMoraSiVencio`). Es el único lugar del servicio que escribe `EN_MORA`.
- El rastro (`comun.bitacora_evento`) y el aviso salen de un solo método (`registrar`) y **una vez por cuota en toda su
  vida**: `INSERT … ON CONFLICT DO NOTHING` de `(claveDelAviso(obligacionId), 'aportes.cuota_en_mora.emitido')` en
  `aportes.evento_consumido` (PK real; `claveDelAviso = UUID.nameUUIDFromBytes("aportes.cuota_en_mora:" + id)`). Dos
  caminos, un reintento o una cuota que sale de la mora y vuelve a entrar no emiten otro. Si el outbox falla, la marca se va
  con el rollback.
- `disparador` del evento: `COBRO_PARCIAL`, `REVERSA_DE_APORTE`, `REEMBOLSO`, `COMPENSACION` (además de los dos que había).
  Pacto actualizado (aditivo; `garantia` no exige ese campo).
- Solo `APORTE_PERIODICO` avisa (mismo alcance que el trabajo diario); un `RECARGO_MORA` vencido sigue quedando `EN_MORA`
  como antes, sin aviso.
- `DevolucionDeUnPago` (nueva): CU-19 y la compensación compartían la misma resta de lo pagado; se separó porque CU-19 ya
  estaba en 299 líneas y el barrido de tamaño (300) bloqueó la regresión.
- R19-02r: `@KafkaListener(…, properties = "auto.offset.reset=earliest")` en `ConsumidorDeCuotasEnMoraKafka` (API verificada
  en `spring-kafka-3.3.16.jar`, `KafkaListener.properties()`).

| Nivel | Prueba (`CU21R19MoraPorOtrosCaminos*Test`, Postgres 16 real) | Resultado |
|---|---|---|
| correcto | reversa, pago parcial, reembolso, compensación de una cuota vencida → `EN_MORA`, 1 aviso, 1 rastro; el vencimiento diario no emite otro | rojo (0 avisos) → PASS |
| límite | vencimiento diario → pago total → reversa: 1 aviso; dos parciales + vencimiento: 1 aviso; parcial sin vencer: `PAGADO_PARCIAL` sin aviso; pago total de vencida: `PAGADO` sin aviso | PASS |
| inválido | el outbox de la mora apunta a un esquema inexistente (el `INSERT` revienta): reversa y pago parcial no dejan ni movimiento, ni mora, ni marca, ni rastro, ni aviso; el reintento sano deja `EN_MORA` con 1 aviso | PASS |

## EJEC-19b — correcciones de REV-19 (H2 del PLAN)

Revisión: `origin/claude/mvp-rev19-p16`, `docs/trabajo/2026-12-03-rev19-p16/INFORME.md` (FAIL: R19-01 Alta, R19-02 Media,
R19-03..06 Baja). Peldaño por área: `aportes` (mora por vencimiento) **TESTED**; `garantia` (expediente automático)
**TESTED contra un doble** del titular; integración con `grupos` para el titular **UNKNOWN / no construida**. Peldaño de H2:
el más bajo en alcance.

| Hallazgo | Estado |
|---|---|
| R19-01 Alta | Corregido: `MoraPorVencimiento` + `MoraPorVencimientoDiaria`; pruebas con el calendario real de `grupos` y el último periodo |
| R19-02 Media | A medias: consumidor y caso de uso en `garantia` por el camino existente de CU-25, contra doble del titular; apagado por omisión |
| R19-03 Baja | Corregido: `FOR NO KEY UPDATE` en los dos disparadores |
| R19-04 Baja | Sin cambio (alcance de `grupos`, REV-8 pregunta 2 sigue abierta) |
| R19-05 Baja | Corregido: `contratos/pactos/aportes-garantia-cuota-en-mora.json` + prueba productor y consumidor |
| R19-06 Baja | Resuelto por R19-01: el trabajo diario pasa a mora lo vencido sin importar por qué camino nació la cuota (no se tocó el endpoint) |

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H2.S1.M1 | Rojo de R19-01 con las pruebas de la revisora adoptadas (`CU21R19RevisionP16Test`; la de caracterización se reescribió como criterio) | `./gradlew :servicios:aportes:integrationTest --tests '*CU21R19*'` | FAIL esperado 3/5 `expected: 1 but was: 0` — `evidencia/h2-m1-rojo.txt` |
| H2.S1.M2 | `MoraPorVencimiento` + `MoraPorVencimientoDiaria` (01:15 La Paz, ShedLock) + `UPDATE` global con precondición y `FOR NO KEY UPDATE` (R19-03); el gancho de la apertura se conserva | `./gradlew :servicios:aportes:integrationTest --tests '*CU21R19*' --tests '*P16*' --tests '*ArranqueTest*' --tests '*CU21RecargosDiarios*'` | PASS: R19 5/5 · P16 6+5 · Arranque 3 · Recargos 3 — `evidencia/h2-m2-verde.txt` |
| H2.S1.M3 | 5 criterios gherkin en CU-21 + fila del evento corregida | `python3 -I scripts/verificar_criterios.py --servicio aportes` | «Sin divergencias entre la boveda y el codigo.» |
| H2.S2.M1 | R19-05: pacto `contratos/pactos/aportes-garantia-cuota-en-mora.json` y prueba del productor; de paso, `@BeforeEach` con el feriado del año (las pruebas R19 dependían del orden) | `./gradlew :servicios:aportes:integrationTest --tests '*CU21PactoCuotaEnMora*' --tests '*CU21R19*' --tests '*P16*'` | PASS 1 + 5 + 6 + 5 — `evidencia/h2-r1905-pacto.txt` |
| H2.S2.M2 | Rojo de R19-02: con el camino existente de CU-25, el sistema como declarante rompe `fk_registro_incumplimiento_reportado_por` | `./gradlew :servicios:garantia:integrationTest --tests '*CU25ExpedienteAutomatico*'` (CU-25 sin ajuste) | FAIL esperado 5/6 — `evidencia/h2-r1902-rojo.txt` |
| H2.S2.M3 | `ConsumidorDeCuotasEnMoraKafka` → `ExpedientePorCuotaEnMora` (titular fuera de la transacción) → `AperturaAutomaticaDelExpediente` (marca del evento + `CU25DeclararIncumplimiento.declarar`, actor sistema = vacío y `es_automatico`) | `./gradlew :servicios:garantia:integrationTest --tests '*CU25*' :servicios:garantia:test --tests '*ConsumidorDeCuotasEnMora*'` | PASS: automático 6/6 (rol real `svc_garantia`), resto CU-25 21/21, borde Kafka 12/12; criterios garantia sin divergencias — `evidencia/h2-r1902-verde.txt` |
| H2.S3.M1 | Regresión `aportes` | `./gradlew --continue --rerun-tasks :servicios:aportes:{test,integrationTest,webTest,testBarrido,check}` | `BUILD SUCCESSFUL`; 95 · 247 · 121 · 4, 0 fallos — `evidencia/h2-regresion.txt` |
| H2.S3.M2 | Regresión `garantia` | `./gradlew --continue --rerun-tasks :servicios:garantia:{test,integrationTest,webTest,testBarrido,check}` | `BUILD SUCCESSFUL`; 53 · 114 · 55 · 2, 0 fallos — `evidencia/h2-regresion.txt` |
| H2.S3.M3 | Esquema ×2 (sin cambios en `sql/`) | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` ×2 | `exit=0` ×2 — `evidencia/h2-esquema-x2.txt` |
| H2.S3.M4 | `ci_pasos.sh` | `bash docs/trabajo/2026-12-01-ejec8-apertura-periodo/evidencia/ci_pasos.sh` | 15 × `exit=0`, `FALLOS: ninguno` — `evidencia/h2-ci-pasos.txt` |
| H2.S3.M5 | Merge limpio | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` | `exit=0` contra `b54455d7e` — `evidencia/h2-merge-tree.txt` |

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H3.S1.M1 | Rojo R19-07: los 4 caminos dejaban `EN_MORA` sin aviso | `./gradlew :servicios:aportes:integrationTest --tests '*CU21R19MoraPorOtrosCaminos*'` | FAIL esperado 5/8 `expected: 1 but was: 0` — `evidencia/h3-m1-rojo.txt` |
| H3.S1.M2 | Punto único de transición + un aviso por cuota | `./gradlew :servicios:aportes:integrationTest --tests '*CU21R19*' --tests '*P16*' --tests '*CU14*' --tests '*CU19*' --tests '*CU21Compensa*' --tests '*CU21ZonaHoraria*'` | PASS 100/100 — `evidencia/h3-m2-verde.txt` |
| H3.S1.M3 | Pacto, README, 10 criterios gherkin en CU-21 | `… --tests '*Pacto*Mora*'` + `python3 scripts/verificar_criterios.py --servicio aportes` | PASS, «Sin divergencias» — `evidencia/h3-m3-pacto-criterios.txt` |
| H3.S1.M4 | `DevolucionDeUnPago`: CU-19 bajo 300 líneas | `./gradlew --rerun-tasks :servicios:aportes:testBarrido` + dirigidos | 4/4 y 100/100 — `evidencia/h3-m4-barrido-y-dirigidos.txt` |
| H3.S2.M1 | R19-02r: listener en `earliest` | `./gradlew :servicios:garantia:test --tests '*ConsumidorDeCuotasEnMora*'` | rojo → PASS 13/13 — `evidencia/h3-r1902r-rojo.txt`, `h3-r1902r-verde.txt` |
| H3.S3.M1 | Regresión `aportes` `--rerun-tasks` | `./gradlew --continue --rerun-tasks :servicios:aportes:{test,webTest,integrationTest,contractTest,sagaTest,testBarrido,check}` | `BUILD SUCCESSFUL`; 95 · 121 · 257 · 4; contractTest/sagaTest NO-SOURCE — `evidencia/h3-regresion.txt` |
| H3.S3.M2 | Regresión `garantia` `--rerun-tasks` | ídem con `:servicios:garantia:` | 54 · 55 · 114 · 2, 0 fallos — `evidencia/h3-regresion.txt` |
| H3.S3.M3 | Esquema ×2 (sin cambio de `sql/`) | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` ×2 | `exit=0` ×2 — `evidencia/h3-esquema-x2.txt` |
| H3.S3.M4 | `ci_pasos.sh` | `bash docs/trabajo/2026-12-01-ejec8-apertura-periodo/evidencia/ci_pasos.sh` | 15 × `exit=0`, `FALLOS: ninguno` — `evidencia/h3-ci-pasos.txt` |
| H3.S3.M5 | Merge limpio | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` | `exit=0` contra `53d7c5f6b` — `evidencia/h3-merge-tree.txt` |
| H1.S1.M1 | Descubierto con test: HOY la apertura del periodo 2 procede y la cuota vencida e impaga del 1 queda `PENDIENTE` | `./gradlew :servicios:aportes:integrationTest --tests '*P16*'` | FAIL esperado en HEAD: `expected: "EN_MORA" but was: "PENDIENTE"` — `evidencia/m1-rojo.txt` |
| H1.S2.M1 | La apertura de N pasa a `EN_MORA` las cuotas anteriores vencidas e impagas, con bitácora y `aportes.cuota_en_mora`, en la misma transacción | `./gradlew :servicios:aportes:integrationTest --tests '*P16*' --tests '*CU21CuotaDelPeriodo*'` | PASS — `evidencia/dirigidos-1.txt`, `dirigidos-3.txt` |
| H1.S3.M1 | 11 casos (abajo), tres niveles | ídem | PASS 6/6 + 5/5, `CU21CuotaDelPeriodoTest` 5/5 — `evidencia/dirigidos-3.txt` |
| H1.S4.M1 | Regresión de `aportes` | `./gradlew --continue --rerun-tasks :servicios:aportes:{test,integrationTest,webTest,testBarrido,check}` | `BUILD SUCCESSFUL`; test 95 · integrationTest 240 · webTest 121 · testBarrido 4 · 0 fallos — `evidencia/regresion-aportes.txt` |
| H1.S4.M2 | Esquema ×2 (sin cambio de `sql/`) | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` ×2 en la misma base | `exit=0` ×2 — `evidencia/esquema-x2.txt` |
| H1.S4.M3 | `ci_pasos.sh` | `bash docs/trabajo/2026-12-01-ejec8-apertura-periodo/evidencia/ci_pasos.sh` | 15 × `exit=0`, `FALLOS: ninguno` — `evidencia/ci-pasos.txt` |
| H1.S4.M4 | Sin conflictos con nice-mayer | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` | `exit=0`; nice-mayer `85c3d8e1f` es ancestro de HEAD — `evidencia/merge-tree.txt` |
| H1.S4.M5 | Evento documentado | `grep -n cuota_en_mora servicios/aportes/README.md` | 1 fila en la tabla de eventos; también en CU-21 «Eventos» |

### Los casos (todos contra Postgres real, rol `svc_aportes`, reloj fijo 2026-07-01)
| Caso pedido | Test | Resultado observado |
|---|---|---|
| Todos al día | `todosAlDia` | 3 cuotas de N; 0 a mora; 0 avisos |
| Una impaga | `unaImpaga` | esa cuota `EN_MORA`, 1 rastro, 1 aviso con payload completo; pagadas siguen `PAGADO` |
| Todas impagas | `todasImpagas` | 3 `EN_MORA`, 3 rastros, 3 avisos; las de N nacen `PENDIENTE` |
| Parcial (extra) | `parcialPasaAMoraSinTocarImportes` | `EN_MORA`; 500.00 / 200.00 / 0.00 / saldo 300.00 intactos; aviso 300.00 |
| Gracia que vence hoy (límite) | `graciaQueVenceHoyNoEsMora` | sigue `PENDIENTE`, 0 avisos |
| Reintento de la apertura | `reintentoDelMismoEvento` | `DUPLICADO`; sin cuota, rastro ni aviso nuevo |
| Reapertura con otro event_id | `reaperturaConOtroEvento` | `GENERADA` con 0 creadas y 0 a mora |
| Dos aperturas concurrentes | `dosAperturasConcurrentes` | suma de `enMora`=3 y `creadas`=3 entre los dos hilos; 1 rastro por cuota; 3 avisos |
| Aislamiento (extra) | `otroGrupoNoSeToca` | la cuota vencida de otro grupo sigue `PENDIENTE` |
| Apertura inválida (sin cupos) | `aperturaInvalidaNoDejaMoraAMedias` | rechazo; la cuota del 1 sigue `PENDIENTE`, 0 avisos, 0 rastros |
| Grupo CONFORMADO sin turnos | `grupoConformadoSinTurnos` | **`aportes` genera y pasa a mora igual**: no ve el estado del grupo. Que un grupo `CONFORMADO` sin sorteo no abra periodos lo tiene que decidir/impedir `grupos` (pregunta 2 de REV-8, sigue abierta) |

## A medias
### H2.S2.M3 + M4 / R19-02 — el expediente automático ya está encendido (TESTED; falta el stack real)
- Qué anda: todo lo de EJEC-19b más el titular real: `grupos` real responde el usuario, 404 y 403/401; `garantia` abre un
  expediente con ese usuario, uno solo ante duplicados, y nada si `grupos` está caído (5/5, `CU25TitularContraGruposRealTest`).
- Qué no anda / falta: (1) recorrido con Kafka real (el jar de `grupos` corre sin broker en la prueba) y traza con `correlationId`;
  (2) en cada entorno la cuenta de servicio `GARANTIA_SERVICIO_*` debe estar cargada: sin ella el titular no se resuelve y los
  avisos quedan reintentándose (falla cerrado, no abre nada); (3) el grupo de consumo `garantia-cuotas-en-mora` lee desde el
  principio del tópico (R19-02r), así que al encender procesa las cuotas pasadas a mora mientras estuvo apagado.
- Dónde quedó: rama `claude/ejec19-titular-participante`, compila, `check` de `grupos` y `garantia` en verde.

### H1 — sigue en TESTED, no VERIFIED
- Qué anda: el cambio de estado, el rastro y el evento, idempotentes y atómicos, demostrados contra Postgres real, ahora
  también por vencimiento diario.
- Qué no anda / falta: recorrido en el stack real (Kafka, relevo del outbox, trabajo programado con ShedLock).
- Dónde quedó: misma rama, compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Recorrido en el stack real con Kafka | TODO | Levantar el stack completo; no se hizo |
| R19-04 grupo `CONFORMADO` sin turnos | sin cambio | `grupos` (REV-8 pregunta 2) |
| R19-08 precondición 3 de CU-25 | sin cambio | DECISION_REQUIRED de Pablo (A6) |
| R19-09 vencimiento diario en una transacción, sin último éxito visible | deuda registrada | Rediseño por lotes de grupo + métrica de último éxito; fuera de este lote |

## Evidencia
EJEC-19c (en `evidencia/`): `h3-m1-rojo.txt`, `h3-m2-verde.txt`, `h3-m3-pacto-criterios.txt`, `h3-r1902r-rojo.txt`,
`h3-r1902r-verde.txt`, `h3-m4-barrido-y-dirigidos.txt`, `h3-regresion.txt`, `h3-sql-texto.txt`, `h3-esquema-x2.txt`,
`h3-ci-pasos.txt`, `h3-merge-tree.txt`.

```text
$ ./gradlew :servicios:aportes:integrationTest --tests '*CU21R19MoraPorOtrosCaminos*'      (antes del cambio)
CU21R19MoraPorOtrosCaminosTest > R19-07 · … reembolso CU-19 … FAILED   expected: 1  but was: 0
… (reversa, parcial, compensación, dos parciales: igual)
8 tests completed, 5 failed
$ ./gradlew :servicios:aportes:integrationTest --tests '*CU21R19*' --tests '*P16*' --tests '*CU14*' …   (después)
BUILD SUCCESSFUL in 45s
integrationTest tests=100 fallos=0 skipped=0
$ ./gradlew --continue --rerun-tasks :servicios:{aportes,garantia}:{test,webTest,integrationTest,contractTest,sagaTest,testBarrido,check}
BUILD SUCCESSFUL in 2m 34s
aportes test 95 · webTest 121 · integrationTest 257 · testBarrido 4 · garantia test 54 · webTest 55 · integrationTest 114 · testBarrido 2 — 0 fallos, 0 skipped
$ bash …/ci_pasos.sh   →  15 × exit=0   FALLOS: ninguno
$ git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD   →  merge-tree exit=0
```
Evidencia de dinero de EJEC-19c (regla 91.6): (1) asientos: **ninguno** — solo cambia el estado de la cuota; el movimiento de
saldo lo hacían ya los casos de uso. (2) Idempotencia: `vencimientoPagoYReversaUnSoloAviso`, `dosParcialesUnSoloAviso`
(UN aviso tras dos/tres caminos; la unicidad la da la PK de `evento_consumido`). (3) Cuadre: `montoPendiente` del aviso =
`saldo_pendiente` (columna generada), sin cambios en importes. (4) Reversa: la reversa CU-14 deja `EN_MORA` con 1 aviso; el
fallo inyectado revierte todo. (5) Redondeo: no aplica (no se calcula ningún importe).

EJEC-19b (en `evidencia/`): `h2-m1-rojo.txt`, `h2-m2-verde.txt`, `h2-r1905-pacto.txt`, `h2-r1902-rojo.txt`,
`h2-r1902-verde.txt`, `h2-regresion.txt`, `h2-esquema-x2.txt`, `h2-ci-pasos.txt`, `h2-merge-tree.txt`.

```text
$ ./gradlew :servicios:aportes:integrationTest --tests '*CU21R19*'          (antes del cambio)
5 tests completed, 3 failed   ·   expected: 1  but was: 0
$ ./gradlew :servicios:garantia:integrationTest --tests '*CU25ExpedienteAutomatico*'   (CU-25 sin ajuste de actor)
6 tests completed, 5 failed   ·   violates foreign key constraint "fk_registro_incumplimiento_reportado_por"
$ ./gradlew --continue --rerun-tasks :servicios:{aportes,garantia}:{test,integrationTest,webTest,testBarrido,check}
BUILD SUCCESSFUL in 2m 37s
aportes 95 · 247 · 121 · 4 — garantia 53 · 114 · 55 · 2 — 0 fallos, 0 skipped
$ bash .../ci_pasos.sh
15 × exit=0 · FALLOS: ninguno
$ git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD
merge-tree exit=0
```

```text
$ ./gradlew :servicios:aportes:integrationTest --tests '*P16*'        (HEAD sin la implementación)
CU21P16PeriodoConImpagasTest > HOY: abrir el periodo 2 deja la cuota vencida e impaga del 1 en PENDIENTE ... FAILED
    expected: "EN_MORA"
     but was: "PENDIENTE"
1 test completed, 1 failed                                          (evidencia/m1-rojo.txt)

$ ./gradlew --rerun-tasks :servicios:aportes:integrationTest --tests '*P16*' --tests '*CU21CuotaDelPeriodo*' \
    :servicios:aportes:testBarrido :servicios:aportes:spotlessJavaCheck
BUILD SUCCESSFUL in 31s
CU21P16AperturaRepetidaTest tests="6" failures="0" · CU21P16PeriodoConImpagasTest tests="5" failures="0"
CU21CuotaDelPeriodoTest tests="5" failures="0" · BarridoTest 2/2 · SinImportesEnLogsBarridoTest 2/2   (evidencia/dirigidos-3.txt)

$ ./gradlew --continue --rerun-tasks :servicios:aportes:{test,integrationTest,webTest,testBarrido,check}
BUILD SUCCESSFUL in 1m 48s
test 95 · integrationTest 240 · webTest 121 · testBarrido 4 · 0 fallos   (evidencia/regresion-aportes.txt)

$ psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql   ×2 en la misma base
exit=0 · exit=0                                                     (evidencia/esquema-x2.txt)

$ bash docs/trabajo/2026-12-01-ejec8-apertura-periodo/evidencia/ci_pasos.sh
15 × exit=0 · FALLOS: ninguno                                       (evidencia/ci-pasos.txt)

$ git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD
merge-tree exit=0                                                   (evidencia/merge-tree.txt)
```
Base: Postgres 16 por Testcontainers (fresca por JVM, `TESTCONTAINERS_RYUK_DISABLED=true`); para `generateJooq` y el
esquema ×2, `postgres:16` en 5433. Docker Hub respondió **429**: la imagen se bajó de `mirror.gcr.io/library/postgres:16`.
Datos de prueba sintéticos; ninguna salida contiene datos de personas.

### Evidencia de dinero (regla 91.6)
1. Asientos generados: **ninguno** — el cambio no mueve plata ni toca el mayor; solo cambia el estado de la cuota.
2. Idempotencia: `reintentoDelMismoEvento` (mismo `event_id` → `DUPLICADO`, 1 rastro, 1 aviso),
   `reaperturaConOtroEvento` (otro id → 0 a mora), `dosAperturasConcurrentes` (suma `enMora`=3 sobre 3 cuotas).
3. Cuadre: no aplica (sin importes movidos); `parcialPasaAMoraSinTocarImportes` prueba que `monto_esperado`,
   `monto_pagado`, `monto_recargo` y `saldo_pendiente` no cambian.
4. Reversa: una cuota `EN_MORA` que se paga sale por el camino existente de CU-21 (`estadoSegunSaldo` → `PAGADO`); no se
   ejercitó en este turno (ver No cubierto).
5. Redondeo: no aplica (no se divide nada; `montoPendiente` es la columna generada `saldo_pendiente`, `NUMERIC(14,2)`).

### Seguridad (regla 90.6)
- Amenaza: doble transición o doble aviso que alimente dos expedientes por la misma falta; cuota de otro grupo afectada;
  mora a medias si la apertura falla.
- Control: precondición en el `UPDATE` con `FOR UPDATE` en orden de id (`MoraAlAbrirRepositorio`), filtro por `grupo_id`,
  misma transacción que la marca de evento y las cuotas (`CU21AbrirCuotaDelPeriodo.procesar`).
- Tests: `dosAperturasConcurrentes`, `otroGrupoNoSeToca`, `aperturaInvalidaNoDejaMoraAMedias`, `reintentoDelMismoEvento`.
- Logs: solo ids y conteos (`ConsumidorDePeriodoAbiertoKafka`); `SinImportesEnLogsBarridoTest` verde.
- Riesgo residual: el evento lleva `montoPendiente` (como `aporte_cobrado` lleva `monto`), por Kafka interno.

## No cubierto

- EJEC-19d: Kafka real (el bootJar de `grupos` corre sin broker; el consumidor de `garantia` se ejercitó llamando al caso de uso);
  traza `correlationId` entre `aportes` → `garantia` → `grupos`; la cuenta de servicio real emitida por `identidad` (el token lo
  firma la prueba con su clave y un JWKS local); `grupos` con el rol `svc_grupos` como usuario del proceso (la prueba lo corre con el
  usuario del contenedor; el rol real sí lo cubre `TitularDelParticipanteRepositorioTest`); el apagado con
  `EXPEDIENTE_AUTOMATICO_HABILITADO=false` (solo por lectura del yml); `ci_pasos.sh` 15/15 no se corrió en esta tanda;
  Kong/gateway (la ruta nueva es interna entre servicios).- EJEC-19c: los caminos se ejercitaron por sus casos de uso con transacción real; los bordes HTTP/Kafka que los disparan
  (`POST` de cobro y reembolso, consumidores de reversa y compensación) no se re-ejecutaron con este escenario (sí en su
  regresión `webTest`/`integrationTest`, verdes).
- EJEC-19c: concurrencia de dos caminos a la vez sobre la misma cuota no se probó con hilos; los caminos toman el candado
  de la fila antes de escribir y la unicidad del aviso la da la PK, no el orden.
- EJEC-19c: tras pasar el SQL de las pruebas nuevas a bloques de texto (por `verificar_seguridad.py`) se re-ejecutaron esas
  dos clases y el barrido (10/10, 4/4), no la regresión completa: el cambio fue solo en esas pruebas.
- EJEC-19c: `earliest` en el listener se verificó leyendo la anotación; sin broker real. Si el expediente se enciende
  después de la retención del tópico, lo más viejo se pierde igual (ver Riesgos).
- EJEC-19b: el `@Scheduled`/ShedLock de `MoraPorVencimientoDiaria` no se disparó por reloj; se probó `MoraPorVencimiento`
  (la misma llamada, contexto de sistema, rol real) y que el bean existe (`ArranqueTest`).
- EJEC-19b: el expediente automático se probó contra un DOBLE del titular; nunca contra `grupos`. El `@KafkaListener` de
  `garantia` no se ejercitó con un broker; sí su `leer` (pacto) y el caso de uso contra Postgres real.
- EJEC-19b: precondición 3 de CU-25 (avisos de CU-81 agotados) no se verifica: la escalera de CU-81 tiene un escalón
  `POST_GRACIA` que puede salir después de abrir el expediente (ver Decisiones, A6). Tampoco lo verifica el camino manual.
- 98.8.4 (caída del dependido) y 98.8.5 (traza cruzando servicios) no se hicieron: el dependido real no existe aún.
- Stack real con Kafka: el `@KafkaListener` y el relevo del outbox no se ejercitaron en este turno; solo el caso de uso con
  su transacción, contra Postgres real.
- El endpoint de operaciones `POST /aportes/periodos/{id}/obligaciones` **no** pasa a mora (no es «la apertura»). Si se
  usa para abrir a mano, la mora no se aplica.
- El periodo 1 por `grupo_iniciado` no aplica mora (no hay periodos anteriores); no se agregó test.
- Pagar una cuota `EN_MORA` después (camino existente de CU-21) no se re-ejercitó con este escenario.
- Prueba de caída del dependido (98.8.4) y traza con `correlationId` cruzando servicios: no aplican sin consumidor; no hechas.

## Desvíos del plan

- EJEC-19d: (a) archivos generados fuera de `grupos`/`garantia` que cambian por su generador y solo con la operación nueva:
  `servicios/auditoria/.../catalogo-operaciones.json`, `apps/backoffice/.../operaciones.json`, `postman/*/grupos*`,
  `scripts/generar_compose.py` y `docker-compose.coolify.yml` (necesarios para que no haya deriva); (b) se corrigió la clave de
  `application.yml` (`expediente-automatico` colgaba de `aportaya:` y no de `aportaya.garantia:`), defecto previo que habría
  dejado la variable de entorno sin efecto; (c) la prueba contra `grupos` real vive en `garantia` y exige `:servicios:grupos:bootJar`
  antes de `integrationTest` (dependencia de tarea de Gradle, no de código); (d) la bóveda de CU-25 ganó 5 escenarios y su texto
  de habilitación se actualizó.- EJEC-19c: H3.S1.M4 (`DevolucionDeUnPago`) no estaba planificada: la regresión falló por el barrido de tamaño
  (`CU19ReembolsarPago.java 308 lineas (limite 300)`; ya tenía 299). Se agregó al plan y se resolvió separando la pieza
  repetida, sin cambiar comportamiento.
- EJEC-19c: `ci_pasos.sh` falló la primera vez en 6b (`verificar_seguridad.py`: SQL concatenado con `+` en las pruebas
  nuevas, aunque solo literales); se pasaron a bloques de texto y se repitió: 15/15.
- EJEC-19c: la prueba de rollback (nivel inválido) se escribió con el verde, no antes: necesita el punto único para inyectar
  el outbox roto. Las aserciones fallan si la marca o la mora sobrevivieran al fallo.
- EJEC-19c: el checkout principal volvió a tener el `gradlew.bat` fantasma; se trabajó en el worktree `/home/user/ejec19c`
  (el `git switch -f` fue denegado por el clasificador; no hizo falta).
- EJEC-19b: la prueba de caracterización de REV-19 (afirmaba el defecto) se reescribió como criterio, con el prefijo
  `R19-01 ·` quitado del nombre porque `verificar_criterios.py` exige que empiece por Dado.
- EJEC-19b: `BaseDeMoraAlAbrir` carga el feriado del año en `@BeforeEach`: las pruebas que no usaban el armado del grupo
  dependían del orden (falló `CU21PactoCuotaEnMoraTest` corriendo solo: «No hay calendario de feriados cargado para 2026»).
- EJEC-19b: no planificado, necesario para `ci_pasos.sh` (6h): `EXPEDIENTE_AUTOMATICO_HABILITADO=false` en
  `scripts/generar_compose.py` y en el `docker-compose.coolify.yml` regenerado.
- EJEC-19b: H2.S2.M4 se agregó al plan al descubrir que el expediente exige `usuario_id` y nadie lo provee.
- EJEC-19b: el `gradlew.bat` con diff fantasma volvió a aparecer en el checkout; se descartó (`git switch -f`), no se
  commiteó.
- Los tests se llaman `CU21P16…Test`: el filtro de `integrationTest` solo incluye `CU*Test`.
- El `UPDATE` vive en una clase nueva `MoraAlAbrirRepositorio` y no en `ObligacionRepositorio`: el barrido de tamaño (300
  líneas) bloqueó la primera regresión (`ObligacionRepositorio.java 338 lineas`). `ObligacionRepositorio` quedó idéntico a
  nice-mayer.
- Las pruebas se partieron en `BaseDeMoraAlAbrir` + dos clases por el mismo barrido; el SQL de las pruebas pasó a bloques de
  texto por `verificar_seguridad.py` (prohibición 2); los 11 escenarios se agregaron al gherkin de
  `docs/CasosDeUso/CU-21 Cobrar el aporte del período.md` porque `verificar_criterios.py` exige un criterio por prueba.
- El checkout principal tenía `gradlew.bat` con diff fantasma de fin de línea (índice CRLF frente a `.gitattributes`): se
  trabajó en un worktree aparte (`/home/user/ejec19`) y quedó un `git stash` («gradlew.bat CRLF noise») en el checkout
  principal. No se tocaron `dev`, `test`, `main` ni nice-mayer.
- El daemon de Docker no estaba corriendo: se levantó `dockerd` en el contenedor.

## Riesgos residuales y deuda

- EJEC-19d: el expediente automático queda ENCENDIDO por omisión también en el compose desplegado. Si la cuenta de servicio de
  garantia no está cargada en un entorno, los avisos de mora se reintentan sin abrir nada (sin pérdida, con ruido de reintentos).
  Esa es la decisión que pide confirmación abajo.- ~~Mora que vence después de abrir N~~: resuelto por R19-01 (trabajo diario).
- Mientras el expediente automático esté apagado, `aportes.cuota_en_mora` se publica y nadie lo consume. EJEC-19c: el grupo
  nuevo arranca en `earliest` (R19-02r), así que al encenderlo lee lo retenido; lo que ya salió de la retención del tópico se
  pierde igual y exige re-emisión desde `aportes.evento_dominio`.
- EJEC-19c: cuotas que hoy ya están `EN_MORA` por los cuatro caminos sin aviso (antes de esta corrección) no reciben aviso
  retroactivo; lo reciben si un movimiento posterior las vuelve a tocar. Una re-emisión por lote es una decisión operativa.
- EJEC-19c: la marca `aportes.cuota_en_mora.emitido` vive en `evento_consumido`, una tabla de consumo; el uso es el mismo
  que ya hace CU-14 (`porOriginal`), pero no es su propósito original. Si se purga esa tabla, una cuota podría volver a avisar
  (garantía igual abre UN expediente por obligación).
- R19-09 (Baja, deuda): el vencimiento diario sigue en UNA transacción para todos los grupos y sin último éxito visible.
- `EN_MORA` hace `alDia = false` en `aportes` y `grupos` niega permuta/traspaso/subasta (señalado por REV-19, R19-02): ahora
  ocurre el día siguiente a la gracia y no un periodo tarde. Es la precondición vigente de esos casos de uso, no una sanción.
- El expediente nace `NOTIFICADO` porque es el único estado de apertura que implementa CU-25 (append-only: `notificado_en`
  no se puede escribir después); no hay consumidor de `garantia.incumplimiento_declarado` que haga llegar el aviso. Es
  deuda previa de CU-25 (igual en el camino manual).
- Dos `cuota_en_mora` de la misma obligación a la vez: uno pierde por la unicidad y se reintenta (probado); con el reintento
  del contenedor de Kafka acotado a 10 s, un perdedor podría descartarse, sin daño (el expediente ya existe).
- `dias_mora` de la fila no se actualiza (nadie lo mantiene hoy); el atraso viaja en el evento.

## Decisiones y ambigüedades (a confirmar con Pablo)

- EJEC-19d: (1) se reutilizó el permiso `SERVICIO_GARANTIA` ya sembrado en vez de crear uno específico: a confirmar con
  Seguridad/Pablo. (2) Encender por omisión en el compose desplegado (y no solo en dev) se tomó porque el pedido era «encender»;
  a confirmar con Pablo antes del despliegue a producción. (3) `grupos` expone el titular de un participante en CUALQUIER estado
  (incluso retirado): el expediente es contra la persona que tenía la cuota; a confirmar con Pablo si un retirado debería excluirse.- **A7 (supuesto, EJEC-19c)**: «una sola vez» se interpretó como **un aviso por cuota en toda su vida**, no uno por cada
  entrada a la mora (una cuota pagada y revertida no abre un segundo expediente; `garantia` igual tiene uno por obligación).
- **A8 (supuesto, EJEC-19c)**: un `RECARGO_MORA` vencido no avisa (mismo alcance que el trabajo diario). Confirmar si el
  recargo impago también debe abrir expediente.
- R19-08 (DECISION_REQUIRED) y R19-04 (de `grupos`) quedan como estaban (A6 y A4).
- **A1 (cerrada por EJEC-19b, R19-02)**: el expediente CU-25 se abre solo, porque CU-25 «Actores y disparador» ya define al
  sistema como detector «vencido el plazo de gracia» y P-16 pide «sigue el debido proceso». Abrirlo no sanciona.
- **A5 (supuesto, EJEC-19b)**: el expediente automático nace `APORTE_IMPAGO`, severidad `LEVE`, `afecto_a_la_entrega=false`,
  evidencia `LOG_SISTEMA`. La gravedad y si afecta la entrega las define la política de sanción; confirmar con Pablo.
- **A6 (DECISION_REQUIRED, Pablo)**: precondición 3 de CU-25 «avisos de CU-81 agotados»: la escalera tiene un escalón
  `POST_GRACIA` configurable. ¿El expediente se abre el día siguiente a la gracia (implementado) o después del último
  recordatorio post-gracia?
- **A2 (supuesto tomado)**: «cuotas del N-1» = cuotas de cualquier periodo anterior a N del grupo, vencidas e impagas (incluye
  una N-2 que hubiera quedado `PENDIENTE`). Confirmar si debe ser solo N-1.
- **A3 (supuesto tomado)**: «vencida» = `fecha_fin_gracia < hoy` (La Paz), la definición que ya usan CU-14 y los recargos.
- **A4**: grupo `CONFORMADO` sin turnos — `aportes` no lo frena (test `grupoConformadoSinTurnos`); es de `grupos`.

## Procesos que quedan corriendo
EJEC-19c: ninguno — contenedor `ejec19c-pg` eliminado, `dockerd` detenido, daemon de Gradle detenido (ver cierre).
EJEC-19b: ninguno — contenedor `ejec19b-pg` eliminado, `dockerd` detenido, daemon de Gradle detenido (`./gradlew --stop`).
