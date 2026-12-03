> **AVANCE: 14 / 20 — 70,0 %.** EJEC-19b EN CURSO. **R19-01** corregido (TESTED): la cuota impaga pasa a `EN_MORA` el día siguiente al fin de su gracia por un trabajo diario, sin depender de otra apertura. **R19-02** (TESTED contra un doble del titular): `garantia` abre el expediente CU-25 con origen `AUTOMATICO_VENCIMIENTO` y su plazo de descargo, sin sanción; **apagado por omisión** hasta que `grupos` exponga el titular del participante (H2.S2.M4 TODO). R19-03 y R19-05 hechos. Faltan regresiones y gates de H2.

# Reporte — EJEC19 · P-16: abrir el periodo N con cuotas del N-1 impagas

- Fecha: 2026-12-03 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec19-p16-periodo-con-impagas` (desde nice-mayer `85c3d8e1f`)
- Decisión de origen: **P-16** (Pablo, 2026-12-03) sobre REV-8 R8-04.
- Peldaño de evidencia (regla 30), por área:
  - `servicios/aportes` (mora al abrir): **TESTED** — dirigidos contra Postgres 16 real (Testcontainers) con el rol
    `svc_aportes`, rojo antes y verde después, regresión completa del módulo en verde.
  - Integración con `garantia` (expediente): **UNKNOWN / no construida** (A1).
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

## EJEC-19b — correcciones de REV-19 (H2 del PLAN)

Revisión: `origin/claude/mvp-rev19-p16`, `docs/trabajo/2026-12-03-rev19-p16/INFORME.md` (FAIL: R19-01 Alta, R19-02 Media,
R19-03..06 Baja). Peldaño de H2 hasta ahora: **TESTED** en `aportes`.

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H2.S1.M1 | Rojo de R19-01 con las pruebas de la revisora adoptadas (`CU21R19RevisionP16Test`; la de caracterización se reescribió como criterio) | `./gradlew :servicios:aportes:integrationTest --tests '*CU21R19*'` | FAIL esperado 3/5 `expected: 1 but was: 0` — `evidencia/h2-m1-rojo.txt` |
| H2.S1.M2 | `MoraPorVencimiento` + `MoraPorVencimientoDiaria` (01:15 La Paz, ShedLock) + `UPDATE` global con precondición y `FOR NO KEY UPDATE` (R19-03); el gancho de la apertura se conserva | `./gradlew :servicios:aportes:integrationTest --tests '*CU21R19*' --tests '*P16*' --tests '*ArranqueTest*' --tests '*CU21RecargosDiarios*'` | PASS: R19 5/5 · P16 6+5 · Arranque 3 · Recargos 3 — `evidencia/h2-m2-verde.txt` |
| H2.S1.M3 | 5 criterios gherkin en CU-21 + fila del evento corregida | `python3 -I scripts/verificar_criterios.py --servicio aportes` | «Sin divergencias entre la boveda y el codigo.» |
| H2.S2.M1 | R19-05: pacto `contratos/pactos/aportes-garantia-cuota-en-mora.json` y prueba del productor; de paso, `@BeforeEach` con el feriado del año (las pruebas R19 dependían del orden) | `./gradlew :servicios:aportes:integrationTest --tests '*CU21PactoCuotaEnMora*' --tests '*CU21R19*' --tests '*P16*'` | PASS 1 + 5 + 6 + 5 — `evidencia/h2-r1905-pacto.txt` |
| H2.S2.M2 | Rojo de R19-02: con el camino existente de CU-25, el sistema como declarante rompe `fk_registro_incumplimiento_reportado_por` | `./gradlew :servicios:garantia:integrationTest --tests '*CU25ExpedienteAutomatico*'` (CU-25 sin ajuste) | FAIL esperado 5/6 — `evidencia/h2-r1902-rojo.txt` |
| H2.S2.M3 | `ConsumidorDeCuotasEnMoraKafka` → `ExpedientePorCuotaEnMora` (titular fuera de la transacción) → `AperturaAutomaticaDelExpediente` (marca del evento + `CU25DeclararIncumplimiento.declarar`, actor sistema = vacío y `es_automatico`) | `./gradlew :servicios:garantia:integrationTest --tests '*CU25*' :servicios:garantia:test --tests '*ConsumidorDeCuotasEnMora*'` | PASS: automático 6/6 (rol real `svc_garantia`), resto CU-25 21/21, borde Kafka 12/12; criterios garantia sin divergencias — `evidencia/h2-r1902-verde.txt` |

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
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
Ninguna microtarea. El **hito H1** queda en TESTED, no VERIFIED:
- Qué anda: el cambio de estado, el rastro y el evento, idempotentes y atómicos, demostrados contra Postgres real.
- Qué no anda: el expediente de CU-25 no se abre a partir del evento (no hay consumidor en `garantia`).
- Qué falta exactamente: (1) decisión A1 de Pablo; (2) si es «automático», un consumidor de `aportaya.aportes.cuota_en_mora`
  en `garantia` que llame a `CU25DeclararIncumplimiento.declarar` con origen `AUTOMATICO_VENCIMIENTO` y resuelva el
  `usuarioId` del participante (el evento no lo trae), más su pacto en `contratos/pactos/`; (3) recorrido en el stack real
  (NGINX→gateway→servicios→Postgres/Kafka) con un periodo 2 abierto por el trabajo de `grupos`.
- Dónde quedó: rama `claude/mvp-ejec19-p16-periodo-con-impagas`, compila, regresión en verde.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Consumidor del expediente en `garantia` | DECISION_REQUIRED | Pablo (A1). No es un bloqueo de ejecución: el contrato del evento existe y está probado del lado productor |
| Recorrido en el stack real con Kafka | TODO (fuera de este turno) | Levantar el stack completo; no se hizo |

## Evidencia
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
- Stack real con Kafka: el `@KafkaListener` y el relevo del outbox no se ejercitaron en este turno; solo el caso de uso con
  su transacción, contra Postgres real.
- El endpoint de operaciones `POST /aportes/periodos/{id}/obligaciones` **no** pasa a mora (no es «la apertura»). Si se
  usa para abrir a mano, la mora no se aplica.
- El periodo 1 por `grupo_iniciado` no aplica mora (no hay periodos anteriores); no se agregó test.
- Pagar una cuota `EN_MORA` después (camino existente de CU-21) no se re-ejercitó con este escenario.
- Prueba de caída del dependido (98.8.4) y traza con `correlationId` cruzando servicios: no aplican sin consumidor; no hechas.

## Desvíos del plan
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
- **Mora que vence después de abrir N**: si la gracia de una cuota del N-1 vence después de que se abrió N, nadie la pasa a
  `EN_MORA` hasta que se abra N+1 (no hay trabajo de vencimiento diario). El trabajo de recargos sí la ve como vencida.
- Sin consumidor de `aportes.cuota_en_mora`: los eventos se publican y nadie los lee todavía.
- `dias_mora` de la fila no se actualiza (nadie lo mantiene hoy); el atraso viaja en el evento.

## Decisiones y ambigüedades (a confirmar con Pablo)
- **A1 (DECISION_REQUIRED)**: ¿el expediente CU-25 se abre solo con origen `AUTOMATICO_VENCIMIENTO`, o lo declara el
  organizador con su evidencia? 91.4: «el sistema no castiga solo»; CU-25 exige evidencia y `usuarioId`.
- **A2 (supuesto tomado)**: «cuotas del N-1» = cuotas de cualquier periodo anterior a N del grupo, vencidas e impagas (incluye
  una N-2 que hubiera quedado `PENDIENTE`). Confirmar si debe ser solo N-1.
- **A3 (supuesto tomado)**: «vencida» = `fecha_fin_gracia < hoy` (La Paz), la definición que ya usan CU-14 y los recargos.
- **A4**: grupo `CONFORMADO` sin turnos — `aportes` no lo frena (test `grupoConformadoSinTurnos`); es de `grupos`.

## Procesos que quedan corriendo
Ninguno: contenedor `ejec19-pg` eliminado, `dockerd` detenido, daemon de Gradle detenido (`./gradlew --stop`).
