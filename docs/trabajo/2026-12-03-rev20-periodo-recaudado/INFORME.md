VEREDICTO: PASS — 0 Alta · 0 Media · 6 Baja

# REV-20 · Segunda pasada sobre EJEC-20b (`aportes.periodo_recaudado` + relectura del recaudo en CU-28)

> **AVANCE: 13 / 13 — 100 %** microtareas de la revisión (6 de la primera pasada + 7 de esta; ver [PLAN.md](./PLAN.md)). El veredicto es sobre la rama revisada, no sobre la revisión.

- Fecha: 2026-12-03 · Revisora: REV-20 (no escribió el código revisado)
- Revisado: `origin/claude/mvp-ejec20-periodo-recaudado` @ `5bcc340d2`, SOLO lo de EJEC-20/20b: `git diff origin/claude/mvp-ejec10-entregas-stepup...origin/claude/mvp-ejec20-periodo-recaudado` (49 archivos). **No se modificó** la rama revisada.
- Esta rama (`claude/mvp-rev20-periodo-recaudado`) incorpora por merge `5bcc340d2` (conflicto único: `CU28Rev20ReversaTrasFondeoTest`, se tomó la versión invertida de EJEC-20b) + el ataque nuevo `CU28Rev20bAtaquesTest`. No es mergeable tal cual (pruebas R20 sin criterio en la bóveda).
- Peldaño alcanzado por la rama revisada en lo revisado: `TESTED` + carrera real contra PostgreSQL; `VERIFIED` no, porque `aportes` es un doble en entregas (ver «No cubierto»).
- Datos: sintéticos. Sin PII en la evidencia.

## Resumen

**R20-01 (Alta) queda cerrado.** CU-28 dejó de ser `@Transactional`: lee el periodo de la entrega, le pregunta el recaudo a
`aportes` FUERA de toda transacción (`RecaudoAntesDeEmitir`) y escribe la orden en otra transacción con ese recaudo como
precondición (`CondicionesDeEmision.exigirRecaudoVigente`): con faltante → 422 AP-CU28-23; sin respuesta o con el periodo
de otro → 422 AP-CU28-24. Lo reproduje y lo intenté romper con ejecución propia contra PostgreSQL real; el invariante
«nunca nace una orden habiendo leído faltante» resistió todos los ataques. **R20-06 cerrado**: CU-19 y la compensación de
núcleo (por su consumidor real) bajan el mismo recaudo que CU-28 relee. **R20-03 cerrado** (pacto `VIGENTE`).
Quedan seis Bajas: tres viejas (R20-02/04/05, registradas como riesgo o DECISION_REQUIRED) y tres nuevas.

## Estado de los hallazgos de la primera pasada
| ID | Sev. | Estado | Evidencia propia |
|---|---|---|---|
| R20-01 | Alta | **CERRADO** | `CU28Rev20ReversaTrasFondeoTest` invertido 1/1 (AP-CU28-23, 0 órdenes, consultas a aportes +1); `CU28RecaudoVigenteTest` 7/7; ataques A3, A4, A6 y el invariante de A2 (s2-02, s2-03) |
| R20-06 | Baja | **CERRADO** | `CU19RecaudoTrasReembolsoTest` 1/1 y `CU21RecaudoTrasCompensacionTest` 1/1 (CU-19 aprobado y el consumidor real de `aporte_no_aplicado` dejan faltante 500 en `GET …/recaudo`) (s2-02) |
| R20-03 | Baja | **CERRADO** | pacto y javadoc del consumidor al día (s2-06) |
| R20-02 | Baja | abierto, registrado como riesgo (REPORTE EJEC-20b:99) | — |
| R20-04 | Baja | abierto, decisión técnica diferida al dueño de entregas (REPORTE:109) | — |
| R20-05 | Baja | abierto, DECISION_REQUIRED (REPORTE:110) | — |

## Hallazgos nuevos (segunda pasada)

### R20b-01 · Baja · Ventana residual entre la relectura y la escritura de la orden (declarada)
- **Dónde:** `CU28EmitirDesembolso.emitir` (lectura en `RecaudoAntesDeEmitir.leer`, escritura en otra transacción).
- **Ejecutado:** A1 (determinista): el doble contesta «completo» y la reversa cae apenas contestó → la orden nace por 6000.00 con aportes informando faltante 500. A2 (carrera real): un hilo revierte una fila REAL de PostgreSQL en su propia transacción con demoras de 0–14 ms mientras otro emite sin transacción exterior (como `DesembolsosController`): 16 rondas → 4 nacidas / 12 rechazadas en la 1.ª corrida y 1 / 15 en la 2.ª. **En todas las nacidas se había leído 6000.00** (el invariante se cumple) y en todas la reversa se confirmó antes de terminar la escritura (la ventana existe). Ninguna rechazada dejó orden ni evento.
- **Por qué Baja:** sin 2PC (regla 98.3.1) la ventana es inevitable sin un protocolo de reserva en `aportes`; pasó de días a milisegundos; EJEC-20b la declaró (REPORTE:97 y :104) y su consecuencia es la misma que «reversa después del desembolso», ya DECISION_REQUIRED (REPORTE:108). Recomendación para esa decisión: que la respuesta incluya retener una orden `ENVIADA_A_PROVEEDOR` todavía no acreditada cuando el periodo deja de estar recaudado (hoy no hay retractación que lo dispare).

### R20b-02 · Baja · La relectura solo mira el faltante, no que lo confirmado cubra el neto de la entrega
- **Dónde:** `CondicionesDeEmision.exigirRecaudoVigente` (compara `faltante` de hoy con el pendiente del fondeo; nunca `confirmado + cubiertoMutual ≥ entrega.neto`).
- **Ejecutado (A5):** aportes informa pozo 5500 / confirmado 5500 (faltante 0) para una entrega fondeada por 6000 → la orden nace por **6000.00**.
- **Por qué Baja:** hoy no hay camino vivo que achique el pozo (`RecaudoRepositorio` solo excluye `ANULADO` y nadie escribe `ANULADO`; misma familia que R20-02). Recomendación: exigir además `confirmado + cubiertoMutual ≥ neto` en la misma moneda (una línea, test A5 invertido).

### R20b-03 · Baja · El backoffice no explica AP-CU28-23/24: muestra «Algo salió mal de nuestro lado. Probá de nuevo»
- **Dónde:** `apps/backoffice/src/app/rutas/operacion/entregas/textos.ts` (sin las dos claves) → `textoDeRechazo` cae a `mensajeDe(422)` de `nucleo/errores.ts`. `grep -rn "AP-CU28-2[34]" apps/backoffice/src` → 0 resultados.
- **Qué pasa:** el contrato es aditivo y no rompe (el consumidor tiene fallback), pero para AP-CU28-23 (reversa: reintentar NO lo cambia) el texto invita a reintentar y culpa al sistema; regla 95.2.3 (error accionable). Fail-closed: no mueve plata.

## Lo que resistió (segunda pasada, ejecución propia)
| Verificación | Resultado | Evidencia |
|---|---|---|
| Esquema ×2 sobre base vacía + humo | exit 0 ×2, 0 errores; humo OK=165 FALLA=0, 62 append-only selladas; 466 tablas | `evidencia/s2-01-esquema-x2.txt` |
| Dirigidos EJEC-20b: `CU28RecaudoVigenteTest` 7/7, `CU28Rev20ReversaTrasFondeoTest` 1/1, `CU19RecaudoTrasReembolsoTest` 1/1, `CU21RecaudoTrasCompensacionTest` 1/1, `CU21PeriodoRecaudadoTest` 6/6, contrato productor 3/3 | PASS | `evidencia/s2-02-dirigidos-ejec20b.txt` |
| A2 carrera reversa↔desembolso contra PostgreSQL real (sin tx exterior) ×16 ×2 corridas | invariante PASS: 0 órdenes con faltante leído; rechazadas = AP-CU28-23 con 0 órdenes y 0 eventos | `evidencia/s2-03-ataques.txt` |
| A3 aportes caído → AP-CU28-24, 0 órdenes, 0 eventos `desembolso_ordenado`; vuelve → MISMA clave emite 1 orden y 1 evento (monto 6000.00); repetir → misma orden, `esNueva=false` | PASS (falla cerrado + idempotencia) | idem |
| A4 aportes responde «periodo sin obligaciones» (422 AP-CU21-05) | no nace orden ni evento | idem |
| A6 8 emisiones concurrentes con claves distintas | 1 NUEVA + 7 AP-CU28-09; 1 orden, 1 evento | idem |
| Asientos y cuadre del mayor | EJEC-20b no genera asientos ni toca `nucleo-financiero`/`sql/` (diff vacío); `desembolso_ordenado` no lo consume núcleo; el rechazo no deja evento (A3). Cuadre cubierto por la regresión de núcleo (integrationTest 544/0) | `evidencia/s2-04-regresion.txt` |
| Contrato aditivo: entregas.yaml 2.11.0→2.12.0 solo agrega AP-CU28-23/24 (422); pacto solo cambia estado/descripción. Productor `contractTest` aportes 3/3; consumidor entregas `contractTest` 4/4 + `PactosDeLaEntregaAutomaticaTest` y `AdaptadoresDelPozoTest` (adaptador HTTP real) en la regresión | PASS (UI: ver R20b-03) | `evidencia/s2-06-contrato.txt` |
| Regresión `--rerun-tasks`: aportes test 95 · webTest 121 · integrationTest 242 (237 + 5 R20) · contractTest 3 · testBarrido 4; entregas (árbol revisado limpio) 62 · 102 · 220 · 4 · 2; núcleo 112 · 120 · 544 · 12 · 4 | 0 fallas del código revisado (los 3 rojos de la 1.ª corrida eran pruebas PROPIAS de REV-20: Kafka no levantado → levantado y 1/1; volcado de Kafka ausente; mi archivo en 300 líneas → 295 y barrido 2/0) | `evidencia/s2-04-regresion.txt` |
| `ci_pasos.sh` sobre el árbol limpio de la rama revisada | 15/15 exit=0, `FALLOS: ninguno` | `evidencia/s2-05-ci-pasos.txt` |

## No cubierto
- `aportes` real detrás de CU-28: en entregas siempre es un doble (el declarado o el respaldado por una fila real de PostgreSQL en A2). El contrato HTTP del adaptador lo cubre `AdaptadoresDelPozoTest`; no se levantaron los dos servicios juntos.
- Caída REAL del dependido (apagar el contenedor de `aportes`) y traza con `correlationId` cruzando servicios (98.8 puntos 4–5).
- Reintentos de un intento de desembolso fallido (orden `EN_PROCESO` días después): no releen el recaudo; hoy no hay integración con proveedor que los ejecute (`anotarRespuesta` sin orquestador vivo), queda dentro de la DECISION_REQUIRED de R20b-01.
- Respuesta HTTP 422 de AP-CU28-23/24 por la capa web: no hay `webTest` que la afirme; se verificó a nivel de caso de uso (`ErrorDeNegocio`, que el manejador común mapea a 422).
- Las suites corren con el usuario dueño de la base, no con `svc_entregas`/`svc_aportes`.
- R20-04 y R20-05 siguen solo por lectura de código.

## Recomendación
PASS: 0 Alta y 0 Media. Antes de prender la entrega automática en un entorno con plata: decidir la reversa post-orden (R20b-01, con retención de la orden viva), endurecer la relectura con `confirmado + mutual ≥ neto` (R20b-02) y agregar los textos AP-CU28-23/24 en el backoffice (R20b-03).

---

# Primera pasada (histórico, sobre `af1a51cfa`)

> Veredicto de la primera pasada: FAIL — 1 Alta · 0 Media · 5 Baja (R20-01 Alta; ver arriba su cierre).

# REV-20 · Revisión independiente de EJEC-20 (`aportes.periodo_recaudado`)

> **AVANCE: 6 / 6 — 100 %** microtareas de la revisión (ver [PLAN.md](./PLAN.md)). El veredicto es sobre la rama revisada, no sobre la revisión.

- Fecha: 2026-12-03 · Revisora: REV-20 (no escribió el código revisado)
- Revisado: `origin/claude/mvp-ejec20-periodo-recaudado` @ `af1a51cfa` contra `origin/claude/nice-mayer-29szbv`. **No se modificó** la rama revisada.
- Rama de esta revisión: `claude/mvp-rev20-periodo-recaudado` (solo tests de ataque nuevos + este directorio). No es mergeable tal cual: los tests `R20` no tienen criterio en la bóveda (gate 6d los marca, ver «No cubierto»).
- Datos: todos sintéticos (ids aleatorios, montos de prueba). Sin PII en evidencia.

## Resumen

La **emisión** en `aportes` es correcta y resistió todos los ataques con ejecución propia contra PostgreSQL real
y Kafka real: outbox en la misma transacción, exactamente un aviso por transición incompleto→completo bajo ráfagas
concurrentes y webhook doble concurrente, payload idéntico al pacto leído por el lector de producción de `entregas`.

El hito falla por la **reversa**: EJEC-20 cerró la parte «una reversa no lo retractaba» con la decisión «basta la
verificación contra el dueño (98.4.2), no hace falta evento compensatorio». Ejecutado: tras fondeo y autorización,
una reversa deja el periodo con faltante y **CU-28 emite igual la orden de desembolso por el pozo entero sin
preguntarle a `aportes`**. Ni hay retractación ni hay relectura en el punto donde sale la plata (R20-01).

## Hallazgos

### R20-01 · Alta · Un periodo ya no recaudado se desembolsa: la reversa no se retracta y CU-28 no relee al dueño
- **Dónde:** `servicios/entregas/.../aplicacion/CU28EmitirDesembolso.java:87` (solo exige `AUTORIZADA`; no consulta `RecaudoDelPozo`); `RegistroDelFondeo.registrar` devuelve el `FONDEADO` previo sin mirar cifras nuevas; decisión de EJEC-20 en `docs/trabajo/2026-12-03-ejec20-periodo-recaudado/REPORTE.md:70`.
- **Qué pasa:** la relectura del recaudo (regla 98.4.2) ocurre solo al **fondear**. Entre fondeo → autorización → desembolso no hay ni evento compensatorio ni relectura. Con la entrega automática de EJEC-20/F3.L2.M01 el fondeo ocurre apenas se completa el periodo, así que la ventana hasta el desembolso (días hasta la mesa) es justo donde caen las reversas de QR/contracargos.
- **Evidencia (ejecución):** `CU28Rev20ReversaTrasFondeoTest` — escenario real de CU-18/CU-22/autorización, doble de `aportes` declarado (regla 65) que pasa de `confirmado 6000` a `confirmado 5500` (faltante 500, como deja CU-14): CU-28 crea orden nueva por `6000.00` y el contador de consultas a `aportes` no se mueve. `evidencia/r05-desembolso-tras-reversa.txt` (1/1 PASS afirmando el comportamiento observado).
- **Por qué Alta:** regla 91 (dinero de terceros sale sin estar recaudado) y 98.4.2 («el número con el que se toma una decisión de dinero se lee de su dueño»). La corrección (releer `GET /aportes/periodos/{id}/recaudo` en CU-28 o al autorizar, y bloquear si hay faltante) no es una decisión de negocio: la regla ya la manda. Lo que sí es DECISION_REQUIRED es qué hacer si la reversa llega **después** del desembolso.
- **Atenuantes:** entrega automática apagada por omisión; el desembolso requiere autorización humana; EJEC-20 declaró «reversa después del fondeo» como riesgo — pero su conclusión «un evento retractación no cambiaría nada: entregas nunca confía en la cifra del evento» es falsa para el tramo fondeo→desembolso.

### R20-02 · Baja · La completitud solo se detecta en CU-21: otro camino que complete el periodo nunca avisaría
- `RecaudoDelPeriodo` cuenta `monto_cubierto_garantia` y excluye `ANULADO`; hoy ningún código de `aportes` escribe esa columna ni pasa obligaciones a `ANULADO` (búsqueda: solo `INSERT … 0` y la lectura de `RecaudoRepositorio`), así que no hay camino vivo. Pero no hay guarda en base: el primer cambio que complete un periodo por cobertura o anulación dejará la saga sin aviso. EJEC-20 lo declaró (A-2, riesgo residual). Recomendación: un test que falle si aparece otro escritor de esas columnas, o centralizar la detección.

### R20-03 · Baja · El pacto y el consumidor siguen diciendo que el productor no existe
- `contratos/pactos/aportes-entregas-periodo-recaudado.json:5` («el productor todavia no lo emite») y `ConsumidorDePeriodoRecaudadoKafka.java:22`. Metadatos de contrato desactualizados (regla 98.1.4: el contrato es la fuente).

### R20-04 · Baja (preexistente en entregas; EJEC-20 lo activa) · Turno con entrega del camino viejo = saga que se reintenta para siempre
- `RegistroDelFondeo.java:108` lanza `22-09` («entrega liquidada por el camino anterior») y `EntregaAutomatica.java:44` trata `22-09` como **reintentable**: la saga queda `postergar` en cada barrido, nunca `FALLIDA`, nadie es avisado. Solo lectura de código (no ejecutado).

### R20-05 · Baja · La entrega automática se adelanta a la mesa (no duplica)
- No hay duplicado: manual (`fondearPozo`) y automática comparten `RegistroDelFondeo` con candado por turno y fondeo único por turno (`FondeoRepositorio.serializarTurno`, `delTurno` → devuelve el `FONDEADO` previo). Pero la automática fondea al completarse el periodo con `fechaProgramada = reloj.hoy()` (`EntregaAutomatica.java:115`) y el método del puerto; la mesa que llega después recibe en silencio el fondeo ajeno con otra fecha/método. Requiere autorización humana para desembolsar. DECISION_REQUIRED (dueño de ADR-055): ¿la fecha programada es la del turno o la de completitud?

### R20-06 · Baja · Análisis de reversa incompleto: CU-19 y la compensación de núcleo también bajan el recaudo
- `CU19ReembolsarPago.java:213` y `CU21CompensarAporte.java:134` (consumidor de `nucleo_financiero.aporte_no_aplicado`) devuelven cuotas a pendiente igual que CU-14; EJEC-20 solo analizó CU-14. Mismas consecuencias que R20-01; la compensación de núcleo corre en paralelo con el consumo del aviso, así que la carrera fondeo-antes-de-compensar es normal, no rara.

## Lo que resistió (ataques propios, PASS)
| Ataque | Resultado | Evidencia |
|---|---|---|
| Reproducir dirigidos 6/6 y contrato productor 3/3 | PASS | `evidencia/r01-dirigidos-ejec20.txt` |
| Atomicidad: rollback después del pago con aviso escrito → 0 avisos, 0 pagos, faltante intacto; el pago real después avisa 1 | PASS | `evidencia/r02-ataques-propios.txt` |
| Ráfaga: 6 cuotas a la vez × 8 periodos → exactamente 1 aviso c/u | PASS | idem |
| Webhook doble concurrente: 8 envíos misma clave × 5 → 1 pago, 1 aviso, 0 errores | PASS | idem |
| Reversa CU-14 concurrente con el último pago × 8 → 0 o 1 según orden; el re-pago que completa avisa siempre +1 | PASS | idem |
| E2E Kafka real: CU-21 → outbox → `Relevo` real → `apache/kafka:3.8.1` → 1 registro en `aportaya.aportes.periodo_recaudado`, clave = periodo, cabeceras `event_id`/`correlation_id`; el lector de producción `ConsumidorDePeriodoRecaudadoKafka.leer` lo acepta con periodo, grupo, motivo y event_id correctos | PASS | `evidencia/r03-e2e-kafka-real.txt` |
| Regresión `--rerun-tasks`: aportes test 95 · webTest 121 · integrationTest 239 (235 + 4 R20) · contractTest 3 · testBarrido 4; entregas test 49 · webTest 65 · integrationTest 77 · testBarrido 2; sagaTest/contractTest entregas sin clases; 0 fallas | PASS | `evidencia/r04-regresion.txt` |
| `ci_pasos.sh` sobre árbol limpio de la rama revisada | 15/15 exit=0, `FALLOS: ninguno` | `evidencia/r06-ci-pasos-rama-revisada.txt` |
| PII: payload de 4 campos sin importes ni personas (contrato + registro real de Kafka); logs nuevos sin datos | PASS (lectura + registro real) | r01, r03 |

## No cubierto
- Saga de entregas **viva** consumiendo de Kafka (`@KafkaListener` + `EntregaAutomatica` + barrido) con los dos servicios levantados: no se ejercitó (requiere `MetodoDeDesembolso`, DECISION_REQUIRED). El E2E cubre productor→Kafka→lector del consumidor, en dos JVM (el registro real se volcó a archivo).
- Caída del dependido y traza con `correlationId` cruzando servicios (98.8 puntos 4–5).
- Kafka por Testcontainers no arrancó en el classpath de `aportes` (`NoClassDefFoundError: org/apache/commons/codec/Charsets`); se usó Kafka real en docker. No se tocó el build.
- Las suites corren con el usuario dueño de la base, no con `svc_aportes`.
- R20-04 y R20-05: por lectura de código, no ejecutados.
- Esta rama no pasa el gate 6d (`verificar_criterios.py` exit=1: pruebas `R20` sin criterio en la bóveda); es esperado para una rama de revisión que no se mergea. 6b pasa.

## Recomendación
FAIL por R20-01. Para pasar: CU-28 (o la autorización) relee el recaudo del dueño y bloquea con faltante, con su test (invertir `CU28Rev20ReversaTrasFondeoTest`), cubriendo también CU-19 y la compensación de núcleo (R20-06); corregir la decisión escrita en el REPORTE de EJEC-20. Bajas: actualizar el pacto (R20-03) y decidir R20-04/R20-05.
