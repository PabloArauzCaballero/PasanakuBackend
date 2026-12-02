> **VEREDICTO: FAIL — 0 Alta · 1 Media (R8-27, reproducida) · 1 Baja (R8-28). R8-23, R8-24, R8-25 y R8-26 CERRADOS.**

# REV-8 · sexta pasada — EJEC-8 H10 (R8-23..R8-26)

- Revisado: `origin/claude/mvp-ejec8-apertura-periodo` @ `8d185b3cb` (lo nuevo desde la quinta pasada: `28b13bad9..8d185b3cb`,
  23 archivos; en producción solo `servicios/aportes`). `nucleo-financiero` no cambió en el rango.
- Fecha: 2026-12-02 · Revisora: REV-8 (no escribí el código) · Sesión de nube, sin interlocutor.
- No se modificó la rama de EJEC-8 ni código de producción. Mi prueba de ataque vivió solo en un worktree local y se borró
  (`git status` limpio antes de `ci_pasos.sh`); su fuente queda en `evidencia/CURev8SextaPasadaTest.java.txt`.
- Peldaño de esta revisión: esquema, regresión de aportes, CI y ataques **corridos por mí** contra Postgres 16 real
  (salidas en `evidencia/sexta-*`).

## Lo que corrí

| Qué | Resultado | Evidencia |
|---|---|---|
| `sql/aplicar.sql` ×2 en Postgres 16 limpio | exit=0 las dos, 463 tablas | `evidencia/sexta-esquema-x2.txt` |
| Regresión `aportes` (`--rerun-tasks` integrationTest + check: test, webTest, testBarrido, spotless) | **443/443 verde**, `BUILD SUCCESSFUL` | `evidencia/sexta-regresion-aportes.txt` |
| Dirigidos R8-23..26 y P-22 (misma corrida) | `CU19CarreraConReversaTest` 3 · `CU14ReversaNoAplicadaTest` 6 · `CU14ReversaDeAporteTest` 8 · `…RechazosTest` 8 · `CU21EventoDeAporteTest` 7 · `ConsumidorDeTransaccionesReversadasKafkaTest` 3 — 0 fallos | idem |
| `ci_pasos.sh` de EJEC-8 (árbol limpio) | 15 pasos exit=0, «FALLOS: ninguno» | `evidencia/sexta-ci-pasos.txt` |
| Mayor, bitácora, logs, pacto B-58 | ver abajo | `evidencia/sexta-mayor-y-logs.txt` |
| Ataques propios A1–A4 (dos transacciones reales, latches + espera por `pg_locks`) | A1, A2, A4 PASS · **A3 FAIL** (R8-27) | `evidencia/sexta-ataques.txt` |

Corridas descartadas, clasificadas (regla 80.4): (1) `ENVIRONMENT` — sin `BD_URL_ADMIN`, `generateJooq` busca
`127.0.0.1:5433` («Connection to 127.0.0.1:5433 refused»); se apuntó a la base local. (2) `DATA` — mi ataque sobre la base ya
usada por la regresión: `duplicate key … uq_usuario_telefono_e164` (fixtura determinista); base recreada. Ninguno es del
producto. Docker Hub respondió sin 429 (`docker pull postgres:16` OK), no hizo falta mirror.

## Estado de los hallazgos anteriores

| ID | Estado | Por qué (verificado sobre `8d185b3cb`) |
|---|---|---|
| R8-23 | **CERRADO** | CU-19 `solicitar` toma `obligaciones.bloquear` (`CU19ReembolsarPago.java:116`) y recién ahí lee el pago; el INSERT lleva la precondición del pago vigente (`PagoRepositorio.java` `solicitarReembolso`, `INSERT … SELECT … WHERE estado vigente IN ('ACREDITADO','CONCILIADO')`); `aprobar` bloquea la obligación antes de ejecutar (`:191`) y `ejecutarReembolso` exige el pago vigente en su escritura. Sin inversión de candados: el único advisory lock es `reembolso\|pago\|clave` y nadie lo toma después del de la obligación. `CU19CarreraConReversaTest` (ambos órdenes + aprobar sobre REVERSADO) verde en mi corrida |
| R8-24 | **CERRADO** | `noAplicada` (`CU14RevertirAporte.java:218-240`) escribe una fila en `comun.bitacora_evento` (append-only con `tg_bitacora_evento_append_only` + cadena de hash; `svc_aportes` solo INSERT; `rol_auditor`/`svc_auditoria` la leen) en la misma transacción, una por original (marca `…no-aplicada`), sin importes; contador `aportes.reversas{resultado}`. A4: SIN_PAGO_QUE_COINCIDA dos veces con eventos distintos → 1 fila, `valor_nuevo` sin el importe (437) ni el usuario |
| R8-25 | **CERRADO** | `outbox.emitir("aportes.aporte_revertido")` en la misma transacción (`CU14RevertirAporte.java` tras la auditoría); A1/A2: exactamente 1 evento. Si avisa/recarga sigue DECISION_REQUIRED (Pablo) |
| R8-26 | **CERRADO** | `CU21EventoDeAporteTest.cumpleElPactoConNotificaciones` lee `contratos/pactos/aportes-notificaciones-aporte-cobrado.json`, verde; el pacto es idéntico byte a byte al de `origin/claude/mvp-ejec12-notificaciones` (`git diff` vacío) |
| R8-04 · R8-09 · R8-10 · R8-17 · R8-14 | sin cambio | fuera de lo nuevo |

## Ataques pedidos

- **Reembolso ‖ reversa**: cubierto por `CU19CarreraConReversaTest` (dos conexiones, dos hilos, espera por `pg_locks`); verde.
- **Reversa ‖ reversa (A1)**: dos eventos distintos de la misma original, la primera transacción abierta con el candado →
  `s1=REVERTIDO s2=YA_REVERTIDO pagado=0.00 cuota=PENDIENTE pago=REVERSADO aporte_revertido=1 marcas=1 filasNoAplicadas=0`. PASS.
- **Mismo mensaje Kafka dos veces en paralelo (A2)**: mismo `eventoId` → `s1=REVERTIDO s2=DUPLICADO pagado=0.00 aporte_revertido=1`. PASS.
- **Reversa no aplicable deja rastro durable (A4)**: 1 fila con `{resultado, obligacionId, pagoId, eventoId, requiereRevision}`. PASS.
- **Contra-asiento cuadrado / sin UPDATE-DELETE sobre el mayor**: `aportes` no nombra `asiento_contable` ni
  `movimiento_contable` (`git grep` vacío); el diff no agrega `UPDATE`/`DELETE FROM`; en el esquema aplicado
  `svc_nucleo_financiero` tiene solo INSERT,SELECT sobre el mayor, con `tg_asiento_cuadrado`, `tg_movimiento_contable_cuadra` y
  los `*_append_only`. El contra-asiento lo escribe `nucleo` (sin cambios en el rango).
- **PII en logs**: el diff no agrega llamadas `info/warn/error/debug`; el `WARN` existente solo cambió el texto (ids + resultado).
- **P-22 y B-58 no rotos**: `CU14ReversaDeAporte*` 8+8 y el consumidor 3 verdes; B-58 ver R8-26.

## Hallazgos nuevos

| ID | Sev. | Dónde | Qué | Evidencia | Arreglo sugerido |
|---|---|---|---|---|---|
| R8-27 | **Media** | `CU14RevertirAporte.java:145-148` (`conReembolsos` cuenta también los SOLICITADOS: `PagoRepositorio.java:162-171`, `<> 'RECHAZADO'`) · `CU19ReembolsarPago.java:191-192` (aprobar no mira si el pago tuvo una reversa no aplicada) | **Reembolso ejecutado sobre plata ya devuelta, por camino secuencial (sin carrera).** Un reembolso apenas SOLICITADO hace que la reversa de `nucleo` quede NO_REVERTIBLE: la plata ya volvió a la billetera, pero en `aportes` el pago sigue ACREDITADO. Después, la aprobación del reembolso pasa todas las precondiciones de R8-23 (el pago "está vigente") y ejecuta. Es la misma invariante que R8-23 («nunca un reembolso vivo sobre un pago cuya plata ya volvió»), violada sin concurrencia; la fila de R8-24 la registra pero nada la consulta antes de aprobar | A3 contra Postgres real: cuota Bs 500 pagada, reembolso Bs 100 SOLICITADO, reversa de los Bs 500 → `NO_REVERTIBLE filasNoAplicadas=1 pago=ACREDITADO`; luego `aprobar` → `EJECUTADO cuota=PAGADO_PARCIAL pagado=400.00 reembolso_ejecutado=1`. En `nucleo` volvieron Bs 500; `aportes` dice que entraron Bs 400 y publica un reembolso de Bs 100 más. EJEC-8 lo asume en su propio test (`CU14ReversaNoAplicadaTest.reprocesoTrasDestrabar:97`: "operaciones rechaza el reembolso" por fuera del sistema) | Que un reembolso SOLICITADO (no movió plata) no bloquee la reversa: contar solo EJECUTADOS en CU-14, con lo que la reversa se aplica y la aprobación posterior ya la frena la precondición de R8-23 (`aprobarSobrePagoReversado`); o, si se mantiene NO_REVERTIBLE, que `aprobar` rechace cuando existe la marca `aportes.transacciones-reversadas.no-aplicada` del pago (guardar el `pagoId` en una marca propia legible por `aportes`, que no tiene SELECT sobre la bitácora). Test secuencial como A3 |
| R8-28 | Baja | `CU14RevertirAporte.java:134-136` (comentario «se puede reprocesar») · `CU14ReversaNoAplicadaTest.reprocesoTrasDestrabar:97` | El «reproceso cuando operaciones destrabe» solo existe con un evento **con otro `eventoId`** de la misma original, que en el test se fabrica a mano; `nucleo` emite un único evento por reversa (outbox) y la marca por evento deja la re-entrega de Kafka en DUPLICADO. No hay herramienta ni caso de uso de reproceso, y la fila `requiereRevision:true` no tiene cierre cuando la reversa termina aplicándose. Hoy el destrabe es 100 % manual | Lectura + `revertir(reentrega)` con `UUID.randomUUID()` en el test | Declararlo como manual en el README/runbook o dar el camino real (re-publicación desde `nucleo` o comando de operaciones) y una fila de resolución en la bitácora |

Conteo de esta pasada: **Alta 0 · Media 1 · Baja 1**.

## No cubierto

- Recorrido del stack de 16 servicios no re-corrido; el contra-asiento de `nucleo` y la re-entrega Kafka real se apoyan en la
  evidencia de EJEC-8 de la quinta pasada (no cambió `nucleo` en este rango). A1/A2 ejercitan `CU14RevertirAporte.procesar`
  directo, no el listener Kafka.
- La regresión corre como superusuario `pasanaku`: los GRANT de `svc_aportes` (INSERT-only sobre `comun.bitacora_evento`) se
  verificaron en el esquema aplicado, no ejercitando el servicio con su rol.
- Regresión de `grupos` no re-corrida: el rango no toca `servicios/grupos`.
- R8-27: el daño de dinero real depende de quién consuma `aportes.reembolso_ejecutado` (hoy nadie en `servicios/*`); el
  saldo de la cuota sí queda mal ya.

## Decisiones y ambigüedades

- R8-27 como Media (no Baja): mismo daño y misma severidad que R8-23 en la quinta pasada; la vía es secuencial, así que no
  depende de una ventana de carrera. Si el negocio prefiere que un reembolso SOLICITADO bloquee la reversa, la defensa tiene
  que ir en `aprobar` — confirmar con Pablo cuál de los dos arreglos.

---


# REV-8 · quinta pasada — EJEC-8 H8/H9 (reconciliación acotada, B-58, P-22)

- Revisado: `origin/claude/mvp-ejec8-apertura-periodo` @ `28b13bad9` contra `origin/claude/nice-mayer-29szbv`;
  lo nuevo desde la cuarta pasada (`56e5b870..28b13bad`, 76 archivos). Consumidor de B-58: `origin/claude/mvp-ejec12-notificaciones`.
- Fecha: 2026-12-02 · Revisora: REV-8 (no escribí el código) · Sesión de nube, sin interlocutor.
- No se modificó la rama de EJEC-8 ni código de producción. La prueba de ataque vivió solo en un worktree local y se
  borró; su fuente queda en `evidencia/CURev8CarreraReembolsoReversaTest.java.txt`.
- Peldaño de esta revisión: regresión y CI **corridos por mí** (salidas en `evidencia/`); el recorrido del stack de 16
  servicios **no** lo re-corrí (ver «No cubierto»).

## Lo que corrí

| Qué | Resultado | Evidencia |
|---|---|---|
| `sql/aplicar.sql` ×2 en Postgres 16 limpio | exit=0 las dos, 463 tablas | `evidencia/esquema-x2.txt` |
| Regresión `aportes` (test, integrationTest, webTest, testBarrido, check) | **433/433 verde**, `BUILD SUCCESSFUL` | `evidencia/regresion-aportes-grupos.txt` |
| Regresión `grupos` (misma batería) | **686/686 verde** | idem |
| Dirigidos P-22 (`CU14ReversaDeAporte*` + consumidor) | 8 + 8 + 3 verde | `evidencia/cu14-dirigidos.txt` |
| `ci_pasos.sh` de EJEC-8 | «FALLOS: ninguno» | `evidencia/ci-pasos.txt` |
| Mayor append-only en el esquema aplicado | `svc_nucleo_financiero`: solo SELECT, INSERT; triggers `append_only`, `tg_asiento_cuadrado`, `tg_movimiento_contable_cuadra`; `aportes` no toca el mayor (`git grep` vacío) | `evidencia/mayor-append-only.txt` |
| Ataque: carrera reembolso CU-19 ↔ reversa CU-14 | **reproducida** (R8-23) | `evidencia/r8-23-carrera-reembolso-reversa.txt` |

Corridas descartadas, clasificadas (regla 80.4): (1) sin Docker → 3 fallos `ENVIRONMENT` («Could not find a valid Docker
environment»: `AislamientoEsquemaTest`, `ArranqueTest` ×2); levanté `dockerd`. (2) con Docker sobre la base de la corrida 1 →
190 fallos `DATA` (`IntegrityConstraintViolation` en `INSERT identidad.usuario`: fixtura determinista sobre base usada).
Base recreada → verde. Ninguno es del producto.

## Estado de los hallazgos anteriores

| ID | Estado | Por qué |
|---|---|---|
| R8-20 | **CERRADO** | `ReconciliacionDeCuotas.java:101` compara `generadas < esperados` (cupos `OCUPADO` con titular, `CalendarioDelGrupoRepositorio.java:141-145`) y re-avisa; `aportes` cuenta solo `APORTE_PERIODICO` no anuladas (`ConsultarCuotasDelPeriodo.java:29-30`), así que un `RECARGO_MORA` no tapa una cuota faltante. Tests de grupos en verde |
| R8-21 | **CERRADO** | Marca `cuotas_confirmadas` (`CalendarioDelGrupoRepositorio.java:167-177`) y el lote excluye los confirmados con la misma cantidad (`:147`); corte ordenado por plazo (`ReconciliacionDeCuotas.java:93-96`) con `vueltasCortadas`. En régimen, cero llamadas por vuelta |
| R8-22 | **CERRADO** | `scripts/ciclo_central_recorrido.py:892-911`: espera por `origen_id = tx AND glosa LIKE 'Reversa:%'` y compara cuenta por cuenta con debe/haber invertidos; la corrida de EJEC-8 da `2.1.01 BOB neto 0.00, 2.1.02 BOB neto 0.00; ESPEJO` (`h9-recorrido.txt:528`) |
| R8-04 · R8-09 · R8-10 · R8-17 · R8-14 | sin cambio | fuera de lo nuevo |

## Lo que resiste (P-22 y B-58)

- **Reversa repetida o concurrente**: dos marcas `evento_consumido` (por evento y por transacción original,
  `CU14RevertirAporte.java:107,114`) en la misma transacción; candado de la obligación (`:118`); `historial_estado_pago` con
  `uq_historial_estado_pago_salida` (`ReversaDePagoRepositorio.java:51-68`). Tests `eventoRepetido`, `mismaOriginalOtroEvento`,
  `concurrencia`, `caidaAMitad` en verde.
- **Precondición en la escritura** de la cuota (`ReversaDePagoRepositorio.java:75-89`: `version`, `moneda`,
  `monto_pagado >= monto`) + `CHECK monto_pagado >= 0` en base.
- **Cuota justo al vencimiento**: `finDeGracia.isBefore(hoy)` (`CU14RevertirAporte.java:140`) con `Reloj.hoy()` en
  `America/La_Paz`; el mismo criterio que CU-21, CU-19, la compensación y el trabajo de recargos (`fecha_fin_gracia < hoy`,
  `ObligacionRepositorio.java:188`). Test `justoAlVencimiento` (mismo día → PENDIENTE, día siguiente → EN_MORA) en verde.
- **Reversa de cuota no PAGADA**: `estadoSegunSaldo` da `PAGADO_PARCIAL`/`PENDIENTE`/`EN_MORA` según saldo; test
  `soloElPagoDelImporte` (Bs 200 + Bs 300) en verde.
- **Contra-asiento**: lo escribe `nucleo-financiero` (no cambió en este rango); el esquema solo concede INSERT y cuadra por
  trigger; `aportes` no escribe asientos.
- **B-58 vs EJEC-12**: compatibles. El productor solo pone `grupoNombre`+`periodoNumero` juntos, nombre no en blanco y
  número > 0 (`HechosDeGruposPorHttp.java:65-68`; `AvisoDeAporteCobrado.java:48-51`); `periodoNumero` viaja como entero JSON.
  El lector de notificaciones exige justamente eso (`ConsumidorDeAvisosDelCicloKafka.java`, `rotulo()`), y ambos pactos
  (`aportes-nucleo-financiero-aporte-cobrado.json` v2 y `aportes-notificaciones-aporte-cobrado.json` v2) describen los mismos
  campos. El rótulo sale del periodo de la obligación y solo si el participante es de ese grupo
  (`ConsultasRepositorio.rotuloDelPeriodo`). Ver R8-26 para lo que falta.
- **PII en logs**: los `info`/`warn` nuevos llevan solo ids y resultados (`ConsumidorDeTransaccionesReversadasKafka.java:55-66`,
  `ReconciliacionDeCuotas.java:106-111`); `grupoNombre` no se loguea.

## Hallazgos nuevos

| ID | Sev. | Dónde | Qué | Evidencia | Arreglo sugerido |
|---|---|---|---|---|---|
| R8-23 | **Media** | `CU19ReembolsarPago.java:111-116` (lee el estado del pago sin el candado de la obligación) · `PagoRepositorio.java:178-200` (INSERT sin precondición) · `CU19ReembolsarPago.java:187-197` (aprobar no vuelve a mirar el pago) · `CU14RevertirAporte.java:128-130` | **Carrera reembolso ↔ reversa.** CU-14 se niega a revertir un pago con reembolso y CU-19 se niega a reembolsar un pago REVERSADO, pero cada uno lo controla con una lectura y bajo candados distintos (CU-14 con la obligación, CU-19 con un advisory lock de pago+clave). Una solicitud CU-19 sin commitear es invisible para CU-14, que reversa; la solicitud commitea igual sobre un pago ya REVERSADO, y la aprobación la ejecuta. P-22 abrió esta vía: antes nadie pasaba un pago a REVERSADO por evento | Prueba de ataque contra Postgres real: un pago de Bs 500 → reembolso `SOLICITADO` sobre pago `REVERSADO` (la aprobación solo la frena `ck_obligacion_aporte_monto_pagado`). **Con dos pagos de Bs 250**: reversa de uno (cuota 250.00) + reembolso de Bs 100 sobre ese mismo pago → `aprobacion=EJECUTADO cuota=PAGADO_PARCIAL pagado=150.00` cuando entraron Bs 250, y sale `aportes.reembolso_ejecutado` por Bs 100 de plata ya devuelta por `nucleo` | En CU-19 `solicitar` tomar `obligaciones.bloquear` antes de leer el pago (el mismo candado que CU-14), o precondición en el INSERT (`INSERT … SELECT … WHERE estado vigente IN ('ACREDITADO','CONCILIADO')`); en `aprobar`, re-leer el pago bajo el candado y rechazar si está REVERSADO. Test de carrera como el de la evidencia |
| R8-24 | **Media** | `CU14RevertirAporte.java:107,114` (marcas antes de decidir) · `:119-131` · `ConsumidorDeTransaccionesReversadasKafka.java:60-66` | **La reversa que no se aplica no deja rastro durable.** Con `SIN_PAGO_QUE_COINCIDA`, `NO_REVERTIBLE` u `OBLIGACION_INEXISTENTE` la transacción commitea las dos marcas de consumido y nada más: la plata ya volvió a la billetera en `nucleo`, la cuota sigue `PAGADO` en `aportes`, y el único aviso es un `WARN` de log («lo resuelve una persona de operaciones»). No hay fila de auditoría, bandeja ni métrica, y el evento no se puede reprocesar (marca por original). Dos fuentes de verdad discrepan sin que nada consultable lo registre (reglas 91.1.5, 90.2.7, 98.2.4: la degradación está escrita en prosa, no es operable) | Lectura del código; el test `conReembolso` confirma el estado final (pago ACREDITADO, cuota PAGADO tras la reversa) y que solo se devuelve `NO_REVERTIBLE` | Registrar el resultado no aplicado en un lugar durable y consultable en la misma transacción (fila de auditoría con `resultado` y `transaccionOriginalId`, o una tabla/bandeja de pendientes de operaciones) y un contador por resultado; así la persona tiene de dónde enterarse |
| R8-25 | Baja | `CU14RevertirAporte.java:150-164` (no hay `outbox.emitir`) · `ObligacionRepositorio.java:183-192` | La reversa no publica ningún hecho (la compensación sí: `aportes.aporte_compensado`, y el PLAN de H9 nombraba «outbox» en el patrón a copiar). Nadie le avisa a la persona que su cuota volvió a estar debida; si estaba vencida pasa a `EN_MORA` y el trabajo diario le crea el recargo sin aviso previo. Que vuelva a EN_MORA es decisión P-22; el aviso no está decidido | Lectura | Emitir `aportes.aporte_revertido` (o reutilizar el sobre de compensado) por outbox; si debe o no avisar/recargar es **DECISION_REQUIRED (Pablo)** |
| R8-26 | Baja | `contratos/pactos/aportes-notificaciones-aporte-cobrado.json` existe solo en la rama de EJEC-12 | La prueba del productor (`CU21EventoDeAporteTest`) verifica el pacto con `nucleo-financiero`, no el de `notificaciones`: hoy la compatibilidad B-58 se sostiene por lectura y porque los dos pactos coinciden a mano (regla 98.1.4) | `git show` de ambos pactos | Al integrar ambas ramas, que el productor también lea el ejemplo de `aportes-notificaciones-aporte-cobrado.json` |

Conteo de esta pasada: **Alta 0 · Media 2 · Baja 2**.

## No cubierto

- No re-corrí el recorrido del stack de 16 servicios (`ciclo_central_stack.sh` + `ciclo_central_recorrido.py`): para el espejo
  exacto, P-22·cuota y la re-entrega por Kafka me apoyo en la evidencia de EJEC-8 (`h9-recorrido.txt`,
  `h9-stack-idempotencia.txt`), que leí pero no reproduje.
- El código de `nucleo-financiero` (CU-14 productor, contra-asiento B-47) no cambió en este rango y no lo re-revisé.
- R8-23 se reprodujo intercalando las transacciones con latches en una prueba de integración; no en el stack con dos
  personas reales. El efecto de dinero del `reembolso_ejecutado` duplicado depende de que alguien lo consuma: hoy no hay
  consumidor en `servicios/*` (`git grep reembolso_ejecutado`), así que el daño actual es el saldo de la cuota.
- Hipótesis no ejercitada (R8-20): un periodo que nunca alcanza `esperados` (p. ej. cupo que entra a mitad de periodo, si
  `aportes` no le genera cuota) se re-avisaría cada hora sin tope. La regla para ese cupo sigue siendo DECISION_REQUIRED.

## Decisiones y ambigüedades

- A9-1 de EJEC-8 (varios pagos iguales, se reversa el más reciente): razonable mientras el evento no traiga `pagoId`; mantiene
  el saldo correcto, pero es justamente lo que hace que R8-23 elija un pago que alguien pudo estar reembolsando.
- Severidad de R8-24 como Media y no Baja: la plata ya se movió en otro servicio y la discrepancia no tiene registro
  consultable. A confirmar con Pablo si un log WARN alcanza como «visible».
