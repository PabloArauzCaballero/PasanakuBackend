# Plan — EJEC-7b · Moneda en el resto de los contratos (B-10) y R7-18

- Fecha: 2026-12-02 · Repos: PasanakuBackend · Orquestadora: session_01979NUjuGtxGjtpR6w8PLXu · Predecesor:
  `docs/trabajo/2026-12-01-ejec7-importe-con-moneda/` (integrado en `claude/nice-mayer-29szbv` @ e950b783).
- Rama: la orquestadora pidió una rama NUEVA `claude/mvp-ejec7b-moneda-resto`. Esta sesión solo tiene permiso de push
  sobre `claude/mvp-ejec7-importe-con-moneda`. Desvío declarado: esa rama se avanzó por fast-forward a
  `origin/claude/nice-mayer-29szbv` @ e950b783 (la misma base pedida) y el trabajo va ahí. La rama nueva se puede crear
  desde el SHA final.
- Resultado observable: (1) CU-14 no adopta un contra-asiento que no sea el inverso exacto del original; (2) los importes
  de los contratos de cumplimiento, garantia, organizador y tarifas viajan con su `moneda` ISO-4217, tomada de su fuente real.
- Kill-test: el caso de REV-7 (un contra-asiento de 1.00 sobre un original de 300.00, escrito por fuera) queda adoptado
  y la reversa se ejecuta; o un importe de esos contratos sigue sin `moneda`, o la trae de un literal.

## Alcance
- IN: `servicios/nucleo-financiero/**` (R7-18); `servicios/{cumplimiento,garantia,organizador,tarifas,inversiones}/**`
  (B-10); los derivados de sus generadores (postman, catálogos, clientes) y la bóveda que los describe.
- OUT: `servicios/aportes/**` y `servicios/grupos/**` (ramas abiertas de EJEC-8 y EJEC-11): quedan como pendientes.
  `apps/**` salvo derivados generados.
- Ambigüedades: se registran por campo cuando no exista fuente real de moneda.

## H1 — R7-18: la adopción exige el inverso exacto
**CA:** Dado un asiento con un contra-asiento escrito por fuera que no es su inverso (1.00 sobre 300.00), cuando se autoriza
el reverso, entonces se rechaza con un código de contrato, no se escribe nada y la solicitud sigue pendiente; con el
inverso exacto, se adopta como antes.
**DoD:** prueba roja → verde; regresión.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Prueba del caso REV-7 en ROJO (contra 1.00 sobre 300.00) | hoy se adopta: la prueba falla | `integrationTest --tests '*CU14ContraAsientoTest'` rojo, salida pegada | HECHO (`evidencia/H1-S1-M1-rojo.txt`: «Expecting code to raise a throwable»; la 1.ª corrida fue ENVIRONMENT, docker caído, descartada) |
| H1.S1.M2 | CU-14 compara línea por línea (cuenta, debe ↔ haber, moneda) antes de adoptar; si no coincide, AP-CU14-06 declarado en contrato y bóveda | la prueba pasa; nada escrito | misma prueba en verde + `verificar_criterios.py` | HECHO (`evidencia/H1-S1-M2-verde.txt`: CU14* 40/40; verificar_criterios OK) |

## H2 — B-10: importes con moneda
**CA:** Dado cada importe listado por el barrido de EJEC-7 en cumplimiento (5), garantia (1), organizador (2) y tarifas (5),
cuando el contrato lo expone, entonces trae `moneda` ISO-4217 de su fuente real, sin quitar ni renombrar nada. Inversiones:
se decide con evidencia si sus 5 campos son importes.
**DoD:** por servicio: compila, tests dirigidos y regresión del servicio con `--rerun-tasks`; `ci_pasos.sh` «FALLOS: ninguno».
**Estado:** HECHO (aportes y grupos fuera de alcance; 3 DECISION_REQUIRED registradas)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S0.M1 | Descubrimiento por campo: quién lo llena y cuál es la fuente real de su moneda | tabla con ruta:línea en este plan | agente de solo lectura + revisión propia | HECHO (tabla abajo) |

### Descubrimiento (H2.S0.M1) y decisión por campo

Reglas comunes, mismo patrón que nucleo-financiero 1.6.0:
- **Salida:** se agrega `moneda` (`BOB|USD`) al lado del importe, sin quitar ni renombrar nada. Requerida si siempre hay
  fuente; requerida y nullable si las filas viejas no la tienen.
- **Entrada:** se agrega `moneda` OPCIONAL. Si el caso de uso conoce la moneda por otro lado y la que llega difiere, se
  rechaza con `AP-VAL-01` sobre el campo `moneda`.
- **Columna nueva:** `moneda CHAR(3) NULL` vía `COLUMNAS_AGREGADAS` + `CHECK` de dominio (patrón R-BIL-29).
- **Nunca** un `BOB` literal. Un parámetro financiero sin moneda con procedencia queda NULL y pasa a DECISION_REQUIRED
  (regla 97.5.4).

| Servicio · campo | Fuente real de la moneda (ruta) | Decisión |
|---|---|---|
| cumplimiento · `SalidaDiligencia.limitesNuevos[].monto` | `catalogo.limite_operativo_billetera.moneda`: `LimiteRepositorio.java:29` ya la lee y `CU02ElevarDiligencia.TopeNuevo` la descarta | pasar la moneda: `moneda` requerida |
| cumplimiento · `SalidaAlcance.limitesSandbox.montoOperacion` | **sin fuente**: `entorno_prueba_regulado` no la tiene y el valor viene del catálogo regulatorio | columna `entorno_prueba_regulado.moneda` NULL + `moneda` nullable; poblarla es un dato regulatorio con procedencia → DECISION_REQUIRED |
| cumplimiento · `ReclamoEnBandeja.montoReclamado` (A-7) | **sin fuente**: `reclamo_cliente` no la tiene | columna `reclamo_cliente.moneda` NULL; `moneda` opcional en la entrada de CU-52, que se guarda; salida nullable |
| cumplimiento · `ReporteRegulatorioEnLista.montoTotal` | suma de `registro_operacion_relevante.monto_equivalente_usd`: es **USD por definición** de lo que suma (`CU43RemitirReportes.java:86-88`) | columna `reporte_regulatorio.moneda` NULL, que CU-43 escribe `USD` por la fórmula (justificado en el código); salida nullable |
| cumplimiento · `EntradaPruebaDeContinuidad.perdidaCuantificada` (entrada) | **sin fuente**; solo va al evento `prueba_continuidad_registrada` | `moneda` opcional en la entrada, que viaja en el evento junto a `perdidaBruta` |
| garantia · `RestriccionVigente.montoQueLaLevanta` | `deuda_participante.moneda`, en la misma fila. **Bug:** `GestionRepositorio.java:33-42` suma deudas de cualquier moneda | agrupar por moneda: `moneda` = la única, o null si hay varias, y `porMoneda[]` aditivo con la suma correcta por moneda. El consumidor de `grupos` NO se toca (fuera de alcance) |
| organizador · `Habilitacion.limiteDeMonto` | **sin fuente**: el límite sale de la propiedad `aportaya.organizador.limite-inicial-de-monto`, sin moneda | columna `organizador.moneda` NULL + `moneda` nullable; su moneda es un parámetro financiero → DECISION_REQUIRED |
| organizador · `EntradaEvaluacion.limiteDeMontoDelNivel` (entrada) | **sin fuente** | `moneda` opcional; si llega, se guarda en `organizador.moneda`; si la fila ya tiene otra, `AP-VAL-01` |
| tarifas · `SimulacionDeTarifario.deltaIngresoEstimado` | `catalogo.tarifario.moneda_base` por FK; `HistorialDeTarifariosRepositorio.java:31,65` ya la lee | `moneda` requerida |
| tarifas · `EntradaPublicacion.deltaIngresoEstimado` (entrada) | `tarifario.moneda_base` del tarifario base (`CambioTarifarioRepositorio.java:28,38`) | `moneda` opcional; si difiere de la base, `AP-VAL-01` |
| tarifas · `SalidaLiquidacion.totalCobrado/ingresoNeto` | las filas de origen la tienen (`devengo_comision.moneda`, `cargo_comision.moneda`). **Bug:** `LiquidacionRepositorio.consolidar` suma monedas sin agrupar | columna `liquidacion_ingresos.moneda` NULL; un período con más de una moneda se rechaza (patrón AP-CU51-07), sin sumar; `moneda` en la salida |
| tarifas · `EntradaLiquidacion.saldoDeLaCuentaDeIngresos` (entrada) | la moneda del consolidado del período | `moneda` opcional; si difiere del consolidado, `AP-VAL-01` |
| inversiones · `Valoracion.valorCuota`, `SalidaComision.{valorCuota, marcaMaximaPrevia, cuotaNetaEstimada, marcaMaximaNueva}` | **SON importes**: precio por cuota (NAV) en la moneda del fondo, 6 decimales. `posicion_inversion.moneda` ya da moneda a los `Dinero` del mismo objeto (`MapeoDeInversiones.java:118-131`, `AnalisisDeLaInversion.java:86-90`) | `moneda` requerida (de la posición) en `Valoracion` y `SalidaComision` |
| aportes · `EntradaProveedor.comisionFija`; grupos · `SalidaGrupo.fondoPorPeriodo` | — | **PENDIENTE, fuera de alcance**: ramas abiertas de EJEC-8 y EJEC-11 |

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | inversiones · `moneda` en `Valoracion` y `SalidaComision` | campo presente con la moneda de la posición (USD incluido) | regresión de inversiones `--rerun-tasks` | HECHO (`evidencia/H2-S1-inversiones-regresion.txt`: test 36, webTest 37, integrationTest 152 en verde; mutante con BOB fijo → 2 FAIL USD) |
| H2.S2.M1 | garantia · `moneda` + `porMoneda[]` en `RestriccionVigente`; la suma deja de mezclar monedas | deudas BOB + USD → `porMoneda` correcto y `moneda` null; una sola moneda → `moneda` | regresión de garantia `--rerun-tasks` | HECHO (`evidencia/H2-S2-garantia-regresion.txt`: test 41, webTest 52, integrationTest 109 en verde; consumidor grupos HechosPorHttpTest 10/10 y CU68* 65/65; 2 mutantes muertos) |
| H2.S3.M1 | tarifas · simulación, publicación, liquidación y saldo; columna `liquidacion_ingresos.moneda`; período con monedas mezcladas → rechazo | dirigidas en verde | regresión de tarifas `--rerun-tasks` | HECHO (`evidencia/H2-S3-tarifas-regresion.txt`: test 23, webTest 63, integrationTest 144 en verde; `H2-S3-tarifas-esquema.txt`; AP-CU35-06; 3 mutantes muertos) |
| H2.S4.M1 | cumplimiento · los 5 campos; columnas `entorno_prueba_regulado.moneda`, `reclamo_cliente.moneda` y `reporte_regulatorio.moneda` | dirigidas en verde | regresión de cumplimiento `--rerun-tasks` | HECHO (`evidencia/H2-S4-cumplimiento-regresion.txt`: test 16, webTest 99, integrationTest 366 en verde en la 2.ª corrida; la 1.ª dio 7 rojos en CU52BandejaTest por dependencia de orden PREEXISTENTE, `FixturaDeUif.limpiar` borra `acta_comite`, que es append-only; 5 mutantes muertos; verificadores exit 0) |
| H2.S5.M1 | organizador · los 2 campos; columna `organizador.moneda` | dirigidas en verde | regresión de organizador `--rerun-tasks` | HECHO (`evidencia/H2-S5-organizador-regresion.txt`: test 15, webTest 51, integrationTest 124 en verde; 3 mutantes muertos; verificadores exit 0) |
| H2.S3.M2 | Criterios gherkin faltantes de inversiones (CU-123/127) y garantia (CU-27): los lotes `86a16e94` y `587fecb9` se commitearon SIN correr el paso 6d (error de proceso mío) | `verificar_criterios.py` exit 0 | `python3 scripts/verificar_criterios.py` | HECHO («Sin divergencias») |
| H2.S6.M1 | Derivados (DDL, catálogos, postman, clientes, barrido) + `ci_pasos.sh` «FALLOS: ninguno» + regresión de nucleo-financiero `--rerun-tasks` | todo en verde | `evidencia/H2-*` | HECHO (`evidencia/H2-S6-ci-pasos.txt` «FALLOS: ninguno» @457515c7; `H2-S6-regresion-nucleo-rerun.txt` 751/751; `H2-S6-ci-12-clientes.txt` exit 0) |

**Ejecución:** un servicio a la vez (un solo build de Gradle a la vez, regla 70 + CLAUDE.md). Cada servicio lo
implementa un subagente con contrato explícito y archivos disjuntos, de a uno; la sesión principal revisa el diff,
corre la verificación y commitea.

## H3 — REV-7, 5.ª pasada (`claude/mvp-rev7-moneda` @ bcba016a): FAIL semántico, R7-19..R7-27
**CA:** cada hallazgo corregido con prueba roja → verde, o declarado con su razón; ningún importe con moneda supuesta
ni sumas de monedas distintas en los caminos señalados; y el REPORTE no afirma «bug corregido» donde solo se cubrieron
los campos nuevos.
**DoD:** dirigidas rojo → verde; regresión `--rerun-tasks` de cada servicio tocado; `ci_pasos.sh` «FALLOS: ninguno».
**Ejecución:** las CHECK compartidas (R7-26) las hace la sesión principal; después, un subagente por servicio y de a uno.
**Estado:** HECHO (todas sus microtareas HECHO; H3.S7.M1 ejecutada como H4.S2.M1; corregido en la tanda 7d)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | R7-26 · CHECK de dominio ISO-4217 (`BOB`/`USD`) con chequeo previo de valores fuera de dominio, por `Restricciones.md`, en `deuda_participante.moneda`, `catalogo.tarifario.moneda_base`, `posicion_inversion.moneda`, `catalogo.limite_operativo_billetera.moneda` y `transaccion_billetera.moneda` (R7-05b) | la base rechaza `XYZ`; `aplicar` corta con mensaje si hay datos fuera de dominio | `psql` + `generar_ddl` ×2 + `aplicar.sql` | HECHO (`evidencia/H3-S1-M1-R7-26-checks.txt`: 5 CHECK creadas, semillas OK, XYZ rechazado, 2.ª aplicación exit 0) |
| H3.S2.M1 | R7-20 + R7-21 · garantía: `montoQueLaLevanta` deja de mezclar (null si hay más de una moneda, `deprecated`); los indicadores de garantía agrupan por moneda, sin `Moneda.BOB` fijo | rojo → verde | regresión de garantía `--rerun-tasks` | HECHO (`evidencia/H3-S2-garantia.txt`: 3 rojos → verde; regresión 41 + 52 + 112; 3 mutantes muertos; grupos HechosPorHttpTest 10/10 con una moneda). `ExpedienteRepositorio:272` (BOB fijo, sin columna) queda PENDIENTE con propuesta |
| H3.S3.M1 | R7-19 · organizador: un límite nuevo sin moneda sobre una ficha con moneda se rechaza (400 AP-VAL-01), sin heredar | rojo → verde (el test que lo convalidaba se corrige) | regresión de organizador `--rerun-tasks` | HECHO (`evidencia/H3-S3-organizador.txt`: rojo 2 FAIL → verde; regresión 15 + 51 + 125; mutante muerto; contrato 1.2.0, sin moneda con moneda guardada → 400 AP-VAL-01) |
| H3.S4.M1 | R7-22 · tarifas: el mes mezclado falla cerrado, sin pérdida silenciosa (queda abierto y deja rastro) y pasa a DECISION_REQUIRED · R7-25: la carrera de `consolidar` se elimina con una sola lectura consistente (o se reproduce y se descarta con prueba concurrente) | dirigidas | regresión de tarifas `--rerun-tasks` | HECHO (`evidencia/H3-S4-tarifas.txt`: R7-25 carrera reproducida 0.65 vs 0.40 → una sola sentencia; R7-22 falla cerrado con detalle y bitácora, DECISION_REQUIRED; regresión 23 + 63 + 146; 4 mutantes muertos) |
| H3.S5.M1 | R7-23 · inversiones: la moneda de `valorCuota` sale de `valor_cuota.moneda`, y quien escribe `valor_cuota` usa la moneda del producto, no `"BOB"` | rojo → verde | regresión de inversiones `--rerun-tasks` | HECHO (`evidencia/H3-S5-inversiones.txt`: rojo 4 FAIL → verde; regresión `--rerun-tasks` 36 + 37 + 155; 2 mutantes muertos; derivados regenerados) |
| H3.S6.M1 | R7-24 · cumplimiento: `reclamo_cliente.moneda` no la escribe ningún camino de producción; se declara y se corrige la descripción del contrato | contrato y REPORTE honestos | `verificar_*` + regresión de cumplimiento | HECHO (`evidencia/H3-S6-cumplimiento.txt`: sin llamador de `ingresar` en src/main; contrato 1.1.1 solo descripción; verificadores OK; regresión `--rerun-tasks` 16 + 99 + 366) |
| H3.S9.M1 | Lote 1 de la tanda 7b (barrido inversiones + cumplimiento, «nunca sumar monedas distintas»): `IndicadoresDeInversion` fijaba `Moneda.BOB` y omitía en silencio las posiciones USD; pasa a agrupar por moneda como garantía (R7-21): una moneda → se publica en ella; varias → sin valor `NO_IMPLEMENTADO`; ninguna → `SIN_DATOS` | rojo → verde (`CUIndicadoresDeInversionTest.dosMonedasNoSePublicanComoUna`) | regresión de inversiones `--rerun-tasks` | HECHO (`evidencia/H3-S9-inversiones-indicador.txt`: rojo 600.00 BOB → verde 4/4; mutante muerto; regresión 36 + 37 + 156) |
| H3.S10.M1 | Lote 1 · inversiones CU-128 (reporte fiscal): `totales` y `conciliacion` sumaban comprobantes de todas las monedas del titular y se etiquetaban BOB (web y fila TOTAL del CSV). Pasa a totales por moneda: `totalesPorMoneda[]` nuevo; `totales` null y montos de `conciliacion` null si hay más de una moneda (deprecated); CSV con una fila TOTAL por moneda. Contrato 1.2.0 | rojo → verde (`CU128Test.dosMonedasNoSeSuman`) | regresión de inversiones `--rerun-tasks` + derivados | HECHO (`evidencia/H3-S10-inversiones-cu128.txt`: rojo (20000 BOB + 10000 USD en un total) → verde; 2 mutantes muertos; regresión 36 + 38 + 157; derivados y verificadores OK) |
| H3.S7.M1 | R7-27 · CU-14: casos de rechazo de adopción con moneda distinta, cuenta distinta y una línea de más o de menos | 3 PASS | `integrationTest --tests '*CU14ContraAsientoTest'` | HECHO (ejecutada como H4.S2.M1: `evidencia/H4-S2-M1-R7-27-cu14.txt`) |
| H3.S8.M1 | REPORTE corregido (sin «bug corregido» exagerado) + `ci_pasos.sh` + regresión de nucleo `--rerun-tasks` | todo en verde | `evidencia/H3-*` | HECHO (`evidencia/H3-S8-cierre.txt` + `H3-S8-ci-pasos.txt`: ci_pasos FALLOS ninguno; núcleo 109 + 113 + 529 `--rerun-tasks`; aplicar.sql ×2 exit 0; REPORTE corregido en `aef6c2fa`) |

## H4 — Tanda 7c (nube, 2026-12-02, EJEC-7 relevo c): P-27 en tarifas + R7-27
**Origen:** decisión **P-27** de Pablo (vinculante, `origin/claude/nice-mayer-29szbv`
`docs/trabajo/2026-12-01-mvp-ciclo-central/REPORTE.md` «Decisiones de Pablo del 2026-12-02»): las tarifas de un mes con
dos monedas se liquidan **por separado, una liquidación por moneda, sin tipo de cambio**. Reemplaza el «falla cerrado»
de R7-22 / AP-CU35-06.
**CA:** Dado un mes con devengos, cobros y costos en BOB y en USD, cuando contabilidad cierra el mes por cada moneda,
entonces quedan dos filas en `liquidacion_ingresos` (una por moneda), cada una con totales solo de su moneda y
cuadrada contra el saldo del mayor en esa moneda; reintentar (mes, moneda) devuelve la misma; ningún total suma monedas.
**DoD:** dirigidas rojo → verde; regresión de tarifas `--rerun-tasks`; esquema `generar_ddl.py` ×2 sin diferencia +
`aplicar.sql` ×2 exit 0; `ci_pasos.sh` «FALLOS: ninguno»; regresión de nucleo-financiero tras R7-27.
**Fuera de alcance (no se toca):** aportes, grupos, entregas, identidad, notificaciones, `apps/*`.
**Estado:** HECHO (tanda 7c)

### Diseño (decisión técnica registrada; ver REPORTE «Decisiones»)
- `EntradaLiquidacion.moneda` (ya existía, opcional) pasa a ser **la moneda de la liquidación que se cierra**: el
  consolidado se calcula solo con los devengos, cobros y costos de esa moneda (una sentencia, R7-25 intacto).
- Mes con una sola moneda y sin `moneda` en la entrada: igual que antes (se toma la única). Mes con dos y sin `moneda`:
  422 AP-CU35-06 con `{periodo, monedas}` y **sin escribir**: no hay un saldo único contra el cual cuadrar (el saldo
  del mayor es por moneda). Ya no es un mes que nunca se liquida: se liquida pidiendo cada moneda.
- `moneda` que no está entre las del mes (con movimientos) o que no es ISO-4217 conocida: 400 AP-VAL-01, sin escribir.
- Idempotencia por **(periodo, moneda)**: índice `UNIQUE (moneda, periodo) NULLS NOT DISTINCT` desde el modelo
  (`<<UQ+moneda>>`), retirando `uq_liquidacion_ingresos_periodo` por `Restricciones.md` (precedente R-REP-02). Una fila
  vieja con moneda NULL (mes vacío o anterior a la columna) sigue siendo «el mes cerrado» para cualquier pedido.
- «Asientos cuadrados por moneda»: CU-35 **no escribe asientos** (el mayor es de nucleo-financiero, invariante 11;
  `asiento_contable_id` es NULL hoy). Lo que este servicio garantiza es: cada liquidación cuadra contra el saldo de la
  cuenta de ingresos **en su moneda**, y su evento `tarifas.liquidacion_cerrada` lleva su `moneda`, uno por moneda.

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Esquema: `liquidacion_ingresos` única por (periodo, moneda) desde el modelo; retiro del índice viejo | dos filas del mismo período con monedas distintas entran; la segunda del mismo (periodo, moneda) o (periodo, NULL) se rechaza | `generar_ddl.py` ×2 sin diferencia; `aplicar.sql` ×2 exit 0; psql de prueba | HECHO (`evidencia/H4-S1-M1-esquema.txt`: sha igual en las 2 corridas; aplicar previo + nuevo ×2 exit 0, 0 ERROR; BOB+USD del mismo mes entran, 2.º BOB y 2.º NULL rechazados por `uq_liquidacion_ingresos_moneda_periodo`, XYZ por CHECK) |
| H4.S1.M2 | tarifas CU-35: una liquidación por moneda (P-27) — repositorio, caso de uso, controlador, contrato 1.2.0 | correcto (BOB+USD → 2 liquidaciones), límite (una moneda; moneda con importe cero; re-ejecución), inválido (sin moneda en mes mixto; moneda no ISO; costo sin moneda) | `integrationTest --tests '*CU35*'` + `webTest --tests '*TarifasMonedaWebTest*'` rojo → verde | HECHO (`evidencia/H4-S1-M2-tarifas-P27.txt`: rojo 5/16 → verde CU35* 29/29; BOB 36.00−0.40=35.60 y USD 18.00−0.25=17.75 en dos filas; 2 mutantes muertos; hallazgo NULL+BOB cerrado con `ex_liquidacion_ingresos_mes_vacio`) |
| H4.S1.M3 | Regresión de tarifas + derivados (postman/catálogos) + verificadores | todo verde | `./gradlew :servicios:tarifas:test :servicios:tarifas:webTest :servicios:tarifas:integrationTest --rerun-tasks` | HECHO (23 + 66 + 153 en verde; 6 verificadores exit 0; derivados regenerados, mismo archivo de evidencia) |
| H4.S2.M1 | = H3.S7.M1 · R7-27 CU-14: tests de rechazo de adopción (moneda distinta, cuenta distinta, línea de más, línea de menos) | 4 PASS (o rojo que revela bug, registrado) | `:servicios:nucleo-financiero:integrationTest --tests '*CU14*'` | HECHO (`evidencia/H4-S2-M1-R7-27-cu14.txt`: CU14ContraAsientoTest 16/16; moneda, cuenta y línea de más → AP-CU14-06 sin escribir; línea de menos → la base la rechaza (R-AUD-05); 2 mutantes muertos) |
| H4.S3.M1 | Cierre: `ci_pasos.sh`, regresión nucleo `--rerun-tasks`, REPORTE | «FALLOS: ninguno» | `evidencia/H4-*` | HECHO (`evidencia/H4-S3-cierre.txt`: ci_pasos «FALLOS: ninguno»; núcleo 109 + 113 + 533 y tarifas 23 + 66 + 153 `--rerun-tasks`) |

## H5 — Tanda 7d (nube, 2026-12-02, EJEC-7 relevo d): integración sin choques + contrato productor R7-31 + bajas REV-7
**Origen:** REV-7 sexta pasada (`origin/claude/mvp-rev7-moneda:docs/trabajo/2026-12-02-rev7-moneda/INFORME.md`, FAIL por
R7-31 Media). El lado consumidor de R7-31 lo corrigió EJEC-11 en `origin/claude/mvp-ejec11-orden-por-calificacion`
(`HechosRestriccionGarantiaContratoTest` + `garantia-1.5.0-restriccion-vigente.json`), en revisión.
**CA:** Dado que esta rama se integra después de nice-mayer y junto a EJEC-11, cuando se mergea, entonces no hay
conflictos de texto con ninguna de las dos; y el productor (garantía) tiene fijado por prueba que publica `RestriccionVigente`
1.5.0 exactamente con las formas que el consumidor de EJEC-11 espera (con monto en una moneda, `null` con varias, `"0.00"`
sin restricción, nunca `null` con `vigente=false`).
**DoD:** merge de nice-mayer con cada conflicto documentado; `git merge-tree` contra EJEC-11 sin CONFLICT; prueba de contrato
productor rojo→verde o verde con mutante muerto; regresión garantía, núcleo y tarifas `--rerun-tasks`; `ci_pasos.sh` 15/15;
`aplicar.sql` ×2 exit 0.
**Fuera de alcance:** `servicios/grupos/**` (EJEC-11), aportes, apps salvo derivados generados; dev/test/main/nice-mayer.
**Estado:** HECHO (tanda 7d)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | `git merge --no-ff origin/claude/nice-mayer-29szbv` en la rama; conflictos resueltos conservando ambos lados (en `docs/trabajo/2026-12-01-mvp-ciclo-central/*` gana nice-mayer), cada archivo documentado | merge commit sin marcadores de conflicto | `git grep -n '^<<<<<<<\|^>>>>>>>'` vacío + `git log -1 --format=%P` con 2 padres | HECHO (`evidencia/H5-S1-merge-y-choques.txt`: merge `ccd726fc` con 2 padres; único conflicto `garantia.yaml` info.version → 1.5.1; sin marcadores; ciclo-central idéntico a nice-mayer) |
| H5.S1.M2 | Derivados tras el merge (postman, catálogos) coherentes con los contratos mergeados | verificadores de derivados exit 0 | `ci_pasos.sh` paso de catálogos/postman | HECHO (`evidencia/H5-S4-ci-pasos.txt`: Postman y catálogo de operaciones sin divergencia tras el merge; generadores sin diferencia) |
| H5.S1.M3 | Sin choque con EJEC-11 | `git merge-tree` sin CONFLICT | `git merge-tree --write-tree HEAD origin/claude/mvp-ejec11-orden-por-calificacion` | HECHO (`evidencia/H5-S1-merge-y-choques.txt`: los 7 CONFLICT de HEAD×EJEC-11 son los mismos 7 de nice-mayer×EJEC-11; 0 introducidos por esta rama; 0 archivos de grupos) |
| H5.S2.M1 | Prueba de contrato PRODUCTOR de `RestriccionVigente` 1.5.0 en garantía: las respuestas reales del productor contra Postgres cumplen el esquema y las formas del pacto de EJEC-11 (correcto: una moneda; límite: dos monedas → `null`; sin restricción → `"0.00"`; inválido: nunca `null` con `vigente=false`, nunca suma monedas) | test verde y mutante (sumar monedas o `null`→`"0.00"`) lo pone rojo | `:servicios:garantia:integrationTest --tests '*RestriccionVigenteContratoProductor*'` | HECHO (`evidencia/H5-S2-M1-contrato-productor.txt`: `RestriccionVigenteProductorContratoTest` 6/6 en `contractTest`; pacto = copia sha256 `c4b566ee…` idéntica a la de EJEC-11; mutantes suma BOB+USD y null→0.00 muertos, 2 FAIL cada uno) |
| H5.S3.M1 | R7-34 · `tarifas.liquidacion_descuadrada`: `agregado_id` derivado de `periodo + moneda` | BOB y USD del mismo mes dan agregados distintos | `:servicios:tarifas:integrationTest --tests '*CU35*'` | HECHO (`evidencia/H5-S3-bajas-tarifas.txt`: `agregadoDelDescuadre(periodo, moneda)`; test R7-34 verde y mutante «ignora la moneda» muerto) |
| H5.S3.M2 | R7-33 · el 2.º cierre concurrente del mismo (mes, moneda) responde la existente (`yaExistia`) o el 409 queda documentado en el contrato | sin 409 no declarado | dirigida de tarifas | HECHO (`evidencia/H5-S3-bajas-tarifas.txt`: `INSERT … ON CONFLICT DO NOTHING` + relectura → el 2.º cierre concurrente recibe la misma liquidación con `yaExistia=true`; 1 fila, 1 evento; mutante sin ON CONFLICT muerto) |
| H5.S3.M3 | R7-32 · un cargo cuya moneda difiere de la de su devengo no queda fuera de las dos liquidaciones en silencio | la base o el cierre lo rechazan con código | dirigida de tarifas / psql | HECHO (`evidencia/H5-S3-bajas-tarifas.txt`: R-TAR-20 en `Restricciones.md` (trigger + prechequeo), rojo «la base acepta» → verde; generar_ddl ×2 mismo sha; aplicar ×2 exit 0) |
| H5.S4.M1 | Cierre: regresión garantía, núcleo y tarifas `--rerun-tasks`, `ci_pasos.sh` 15/15, `aplicar.sql` ×2, REPORTE | todo verde | `evidencia/H5-*` | HECHO (`evidencia/H5-S4-cierre.txt`: 1223/1223 `--rerun-tasks` (garantía 41+58+116+6, núcleo 109+113+533, tarifas 23+66+158); ci_pasos 15/15 «FALLOS: ninguno»; aplicar.sql ×2 con esquema previo y ×2 en base limpia exit 0) |

## H6 — Tanda 7e (nube, 2026-12-03, EJEC-7 relevo e): integración 24 en rojo → rama lista para integrar
**Origen:** `origin/claude/nice-mayer-29szbv:docs/trabajo/2026-12-01-mvp-ciclo-central/evidencia/integracion-24-NO-integrada.txt`
(INTEG-T2b, @ 6cda1983c): tras el merge, `nucleo-financiero:compileJava` falla (`Map` sin import), `testBarrido` en rojo por
10 archivos ≥300 líneas de EJEC-7 y `tarifas:spotlessJavaCheck` en rojo.
**CA:** Dado el merge de nice-mayer en esta rama, cuando se corren los gates de la integración, entonces compila, ningún
archivo llega a 300 líneas, spotless y `check` pasan, la regresión de los servicios tocados queda en 0 fallos con los
mismos tests (ninguno borrado ni debilitado) y `git merge-tree` contra nice-mayer no tiene CONFLICT.
**DoD:** spotlessCheck, check, testBarrido exit 0; regresión `--rerun-tasks` (garantía, núcleo, tarifas, cumplimiento,
organizador, inversiones, grupos: test, webTest, integrationTest, contractTest, sagaTest) 0 fallos; `aplicar.sql` ×2 +
semillas ×2 + humo; `ci_pasos.sh` 15/15; `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` limpio.
**Fuera de alcance:** cambiar comportamiento; dev/test/main/nice-mayer; servicios/grupos salvo correr su regresión.
**Estado:** HECHO (tanda 7e)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H6.S1.M1 | `git merge --no-ff origin/claude/nice-mayer-29szbv` con los conflictos resueltos como la integradora (CU14 → `CU14ContraAsientoAdopcionTest` con R7-18/R7-27; metadata regenerada; plan maestro con cifras de `verificar_boveda`; 203→204 en planes 05/06 y `Seguridad.md`) | 2 padres, sin marcadores, @Test CU14ContraAsiento* = 14 | `git grep '^<<<<<<<'` vacío; `verificar_boveda.py` sin FALLAS | HECHO (merge `7d8031b89`; 4+3+3+4 = 14 @Test; verificar_boveda y verificar_seguridad sin FALLAS) |
| H6.S1.M2 | Restituir `import java.util.Map` en `CU14ReversarTransaccion` | compila | `:servicios:nucleo-financiero:testClasses` rc=0 | HECHO (rc=0; luego el `Map.of` pasó a `ContraAsientoDelReverso`) |
| H6.S2.M1 | Partir por responsabilidad los 3 de producción ≥300: `CU14ReversarTransaccion` → `ContraAsientoDelReverso`; `CU52AtenderReclamo` → `ReintentoDeRespuesta`; `OrganizadorRepositorio` → `FilasDeOrganizador` | <300 y sin cambio de comportamiento | `testBarrido` + regresión del servicio | HECHO (CU14ReversarTransaccion 270 + ContraAsientoDelReverso 71; CU52AtenderReclamo 284 + ReintentoDeRespuesta 30; OrganizadorRepositorio 265 + FilasDeOrganizador 51; testBarrido exit 0; regresión núcleo/cumplimiento/organizador 0 fallos — `evidencia/ejec7e-regresion.txt`) |
| H6.S2.M2 | Partir los 7 tests ≥300 sin borrar ni debilitar: `CU43Test` (+`BaseDeCU43`), `CumplimientoControllerWebTest` (+`CumplimientoPlazosWebTest`), `RestriccionVigenteProductorContratoTest` (+`BaseDelPactoRestriccionVigente`), `CU123Test` (+`CU123FondoTest`), `InversionesAnalisisWebTest` (+`InversionesReporteFiscalWebTest`), `InversionesControllerWebTest` (+`InversionesRescateWebTest`), `CU35MonedaTest` (+`BaseDeCU35Moneda`, `CU35MonedaBordesTest`) | mismo número de @Test por familia y todos verdes | conteo de @Test antes/después + regresión | HECHO (conteos por familia iguales: CU43 sin cambio, CumplimientoControllerWeb 10 = 4+6, CU123 15 = 7+8, InversionesAnalisisWeb 11 = 9+2, InversionesControllerWeb 12 = 9+3, CU35Moneda 12 = 6+6; totales JUnit por servicio y suite idénticos a la integración 24) |
| H6.S3.M1 | spotlessApply (tarifas) + spotlessCheck, check, testBarrido | exit 0 | `evidencia/ejec7e-gradle-codigo.txt` | HECHO (spotlessCheck, testBarrido y check exit 0) |
| H6.S3.M2 | Regresión `--rerun-tasks` de los 7 servicios | 0 fallos | `evidencia/ejec7e-regresion.txt` | HECHO (BUILD SUCCESSFUL, 143 tareas ejecutadas, 0 failures/0 errors en las 33 suites) |
| H6.S3.M3 | Esquema ×2 + semillas ×2 + humo; `ci_pasos.sh` 15/15 | exit 0 / «FALLOS: ninguno» | `evidencia/ejec7e-esquema.txt`, `evidencia/ejec7e-ci-pasos.txt` | HECHO (aplicar ×2 exit 0, 463 tablas; semillas 126 → 0; guarda dev OK; humo 165 OK / 0 FALLA; verificaciones 0 filas; ci_pasos 15/15 «FALLOS: ninguno») |
| H6.S3.M4 | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` limpio (re-merge si avanzó) | sin CONFLICT | salida pegada en `evidencia/ejec7e-merge-tree.txt` | HECHO (re-merge de nice-mayer @ 53d7c5f6b, solo docs; merge-tree = solo el árbol, exit 0, sin CONFLICT) |

## H7 — Tanda 7f (nube, 2026-12-03, EJEC-7 relevo f): integración 27 en rojo (front) → rama lista para integrar
**Origen:** `origin/claude/nice-mayer-29szbv:docs/trabajo/2026-12-01-mvp-ciclo-central/evidencia/integracion-27-NO-integrada.txt`
(INTEG-T2d, @ 872c7211c): backend verde; `yarn typecheck` rojo en `@aportaya/movil` (cliente Dart de garantía 1.5.0:
`RestriccionVigente` exige `moneda`/`porMoneda`; `pantalla_mi_estado.dart:93` recibe `String?`) y `yarn test:front` rojo en
`@aportaya/simulado` (11 ejemplos sin los campos de moneda requeridos).
**CA:** Dado el merge de nice-mayer en esta rama, cuando se corren los gates exactos de la integradora, entonces typecheck y
test:front quedan verdes con la app mostrando la moneda real del dato (por moneda si el contrato no da una única), los tests
actualizados con datos sintéticos coherentes (`BOB`) sin debilitar aserciones, y el resto de los gates sigue verde.
**DoD:** `generateOpenApiClients`, `yarn install --immutable`, builds de tokens/simulado/diseno-flutter/movil, `yarn lint`,
`yarn typecheck`, `yarn test:front` 14/14, `ci_pasos.sh` 15/15, spotlessCheck/check/testBarrido, `git merge-tree` limpio.
**Fuera de alcance:** cambiar contratos; backend salvo que el merge lo afecte; dev/test/main/nice-mayer.
**Estado:** HECHO (tanda 7f)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H7.S1.M1 | `git merge --no-ff origin/claude/nice-mayer-29szbv` | 2 padres, sin marcadores | `git grep '^<<<<<<<'` vacío | HECHO (merge `284a2bb0f`, sin conflictos) |
| H7.S2.M1 | `pantalla_mi_estado.dart` usa la moneda real de `RestriccionVigente` (o el desglose `porMoneda`) | `flutter analyze` sin errores en movil | `yarn typecheck` (movil) | HECHO (`dart analyze --fatal-infos`: No issues found; ver `evidencia/ejec7f-gates.txt`) |
| H7.S2.M2 | Tests h8/h10/montos con `moneda`/`porMoneda` sintéticos BOB, aserciones intactas; goldens solo si cambió lo visible | tests verdes | `flutter test` de los 3 archivos | HECHO (`evidencia/ejec7f-movil-dirigidos.txt`: 27/27, +2 casos nuevos «dos monedas sin sumar» y «vigente sin deudas: sin monto inventado»; goldens verdes sin regenerar) |
| H7.S3.M1 | 11 ejemplos del simulado completos con moneda BOB sintética | 425/425 | `yarn workspace @aportaya/simulado test:front` | HECHO (`evidencia/ejec7f-simulado.txt`: 425/425; solo los 11 ejemplos tocados, `moneda` BOB sintética o `null` donde el contrato lo prevé — restricción no vigente, liquidación sin movimientos —; `simulacion.moneda` = `monedaBase` del tarifario; `totalesPorMoneda` desde `totales` + `conciliacion` del mismo ejemplo) |
| H7.S4.M1 | Gates exactos de la integradora en orden | todos exit 0 / 14/14 / 15/15 / sin CONFLICT | `evidencia/ejec7f-*.txt` | HECHO (sobre HEAD tras el re-merge: front 14/14, lint 10/10, typecheck 14/14, ci_pasos 15/15, spotless/check/testBarrido exit 0, esquema ×2, merge-tree limpio) |
| H7.S1.M2 | Re-merge de nice-mayer @ 4e00e352a (integraciones 28-29: aportes, garantía, auditoría, movil, backoffice, simulado) y repetir los gates sobre la combinación | sin marcadores; gates verdes | `git grep '^<<<<<<<'` vacío + gates H7.S4.M1 | HECHO (merge `3d3608c77`, sin conflictos) |
| H7.S1.M3 | Merge de nice-mayer @ 4ffb760c4 (integraciones 30-31): 6 CONFLICT en generados y cifras | resueltos con sus generadores y `verificar_boveda` | ci_pasos 15/15 | HECHO (merge `c66f371d5`; `evidencia/ejec7f-ci-pasos.txt`) |
| H7.S4.M2 | Regresión `--rerun-tasks` de los 7 servicios (el merge trae `plataforma/comun-*`, garantía y auditoría) | 0 failures / 0 errors | `evidencia/ejec7f-regresion.txt` | HECHO con un intermitente preexistente registrado (`evidencia/ejec7f-regresion.txt`: sobre `9f6da8f2d` (merge nice-mayer @ 4ffb760c4), 2459 tests, 1 falla en `CU10ServidorRealTest` = conexión al proceso Python del doble sin bytes; aislado 3/3 verde y suite completa de nucleo-financiero re-corrida 793/0; ni el test ni el doble cambian en esta rama) |
