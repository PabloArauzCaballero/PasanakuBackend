VEREDICTO: FAIL — 1 Alta · 0 Media · 5 Baja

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
