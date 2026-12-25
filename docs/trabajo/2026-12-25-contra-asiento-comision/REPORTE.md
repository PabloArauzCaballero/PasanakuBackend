# Reporte — contra-asiento de la comisión devuelta (s6)

> **AVANCE: 6 / 6 — 100,0 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/s6-contra-asiento-comision-20261225` (desde `dev`)
- Origen: `2026-12-10-dec7-corr-h3`, fila H1.S1.M1 (H3.S8.M3), A MEDIAS por la falta de contra-asiento (sesión s4, PR #968). **No se editó el PLAN de dec7-corr-h3**: lo cierra la orquestadora al mergear.
- Peldaño de evidencia (regla 30): **`TESTED`** en `nucleo-financiero` y en `tarifas`: tests dirigidos contra PostgreSQL 16 real (Testcontainers), regresión del módulo y arranque en verde. **No `VERIFIED`**: `tarifas` y `nucleo-financiero` no se levantaron juntos ni con Kafka real; el productor se ejercitó como **doble de contrato** (regla 65), con la forma exacta de `CU33DevolverComision.autorizar` y `AsientoDeComision.comoCarga`.

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `tarifas.comision_devuelta` lleva `moneda` (regla 91.1.2); esquema regenerado con el extractor oficial | `./gradlew :servicios:tarifas:integrationTest --tests '*CU33*'` | PASS 32/32 (después 57/57 con CU31) · `evidencia/h1s1m1-tarifas-cu33.txt`, `h1s3-regresion.txt` |
| H1.S2.M1 | Correcto: devolución de todo el devengo = reversa de CU-24 enlazada (`asiento_reversa_id`); el mismo evento dos veces deja UN asiento y una marca | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CUConsumoDeComisionDevuelta*'` | PASS 11/11 (hoy en dos clases: 6 + 5) · `evidencia/h1s2-integracion.txt`, `h1s2-integracion-junit.xml` |
| H1.S2.M2 | Límite: parcial proporcional; tres parciales dejan el devengo en 0 en cada cuenta; fuera de orden queda en 0; residuo de redondeo asignado; devengo sin impuesto; dos devoluciones en paralelo quedan en 0 (5 vueltas) | idem | PASS (mismo XML) |
| H1.S2.M3 | Inválido: devengo no asentado (AP-CU24-06), excede / tras la reversa (AP-CU24-05), otra moneda, 0, negativo, 3 decimales (AP-CU24-07): sin asiento y **sin marca** (el reproceso reintenta) | idem | PASS (mismo XML) |
| H1.S2.M4 | Borde Kafka `ConsumidorDeComisionDevueltaKafka`: lee cabeceras, clave (= devolución) y carga; evento sin `moneda` se lee; sin clave/cabecera/JSON, id no UUID, monto, moneda o `total` mal formados se rechazan | `./gradlew :servicios:nucleo-financiero:test --tests '*ComisionDevueltaKafka*'` | PASS 3/3 · `evidencia/h1s2m4-kafka.txt` |
| H1.S3.M1 | Regresión: nucleo unit completo, integración CU-24 + consumidores + asientos, tarifas CU31/CU33, spotless, arranque | ver Evidencia | PASS · 161/161, 135/135, 57/57, Arranque 6/6 · `evidencia/h1s3-*.txt` |

## A medias

ninguna

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| (fuera de alcance) consumidor de `tarifas.comision_cobrada` (asiento de caja del cobro) | TODO · DECISION_REQUIRED | Pablo (contabilidad): qué cuenta de caja/banco de la plataforma recibe el cobro de comisiones. Sin esa cuenta no se asienta (97.5.4: no se inventa plan de cuentas). Ver A2 |

## Evidencia

### Saltos de la operación (98.8.1)
1. `tarifas` · CU-33 `autorizar`: ejecuta la devolución, emite la nota de crédito y escribe `tarifas.comision_devuelta` en su outbox (clave = devolución) en la misma transacción.
2. Relevo → Kafka `aportaya.tarifas.comision_devuelta`.
3. `nucleo-financiero` · `ConsumidorDeComisionDevueltaKafka` → `ConsumoDeComisionDevuelta`: candado por devengo, marca `evento_consumido`, contra-asiento con CU-24, todo en una transacción. CU-24 publica `nucleo_financiero.asiento_registrado|asiento_reversado` por su outbox.

### 91.6.1 — Asientos generados (salida de `CUConsumoDeComisionDevueltaTest`, importes sintéticos)
```text
# devengo 11.30 (ingreso 10.00 + impuesto 1.30), devolución TOTAL -> reversa CU-24
EVIDENCIA reversa-total · 1.2.01 CxC debe=0.00 haber=11.30 BOB
EVIDENCIA reversa-total · 2.2.01 impuesto debe=1.30 haber=0.00 BOB
EVIDENCIA reversa-total · 4.1 ingreso debe=10.00 haber=0.00 BOB
EVIDENCIA reversa-total · SUMA debe=11.30 haber=11.30
# devolución PARCIAL de 5.00
EVIDENCIA parcial-5.00 · 1.2.01 CxC debe=0.00 haber=5.00 BOB
EVIDENCIA parcial-5.00 · 2.2.01 impuesto debe=0.58 haber=0.00 BOB
EVIDENCIA parcial-5.00 · 4.1 ingreso debe=4.42 haber=0.00 BOB
EVIDENCIA parcial-5.00 · SUMA debe=5.00 haber=5.00
```
(Los códigos reales del plan son de las cuentas sintéticas de la prueba; el rol `1.2.01 / 4.1 / 2.2.01` es el mapeo D21.)

### 91.6.2 — Idempotencia (mismo evento dos veces)
```text
EVIDENCIA idempotencia · 1ra=REVERSADO 2da=DUPLICADO asientos_del_devengo=2 marcas=1
```
`asientos_del_devengo=2` = el devengo + UNA reversa. La marca es `INSERT … ON CONFLICT DO NOTHING` sobre la clave única de `evento_consumido`, en la misma transacción que el asiento.

### 91.6.3 — Cuadre desde el mayor
Consulta usada (por cuenta, sumando el devengo y todas sus correcciones):
```sql
SELECT COALESCE(SUM(m.debe - m.haber), 0)
  FROM nucleo_financiero.movimiento_contable m
  JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
  JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
 WHERE a.origen_tipo = 'COMISION' AND a.origen_id = :devengo AND c.codigo = :codigo
```
```text
# tres devoluciones 3.33 + 3.33 + 4.64 de un devengo de 11.30: la última toma el remanente exacto
EVIDENCIA ultima-de-tres-4.64 · 1.2.01 CxC debe=0.00 haber=4.64 BOB
EVIDENCIA ultima-de-tres-4.64 · 2.2.01 impuesto debe=0.54 haber=0.00 BOB
EVIDENCIA ultima-de-tres-4.64 · 4.1 ingreso debe=4.10 haber=0.00 BOB
EVIDENCIA ultima-de-tres-4.64 · SUMA debe=4.64 haber=4.64
EVIDENCIA cuadre · tras 3 devoluciones: saldo CxC=0.00 ingreso=0.00 impuesto=0.00
```
Esperado: 0.00 en las tres cuentas. Obtenido: 0.00. El cuadre por asiento lo garantiza además el trigger diferido de la base (`SUM(debe) = SUM(haber)`) y `CuadrarPartidas` de CU-24.

### 91.6.4 — Caso de reversa
La devolución total genera el contra-asiento de CU-24 (`reversar`) con `asiento_reversa_id` = asiento del devengo (aserción en `devolucionTotalUnaVez`); la parcial genera un asiento inverso proporcional con el mismo origen (`COMISION`, devengo). Nada se edita ni se borra.

### 91.6.5 — Redondeo declarado
`HALF_EVEN` a 2 decimales por línea (`parte = original × monto / total`). Residuo de cada lado → su línea de mayor importe (desempate por id de cuenta). Una línea que queda en 0.00 no se escribe (el mayor no admite importe cero). La devolución que **agota** el devengo toma, cuenta por cuenta, `original − ya devuelto`: el residuo nunca se pierde. Caso real ejercitado:
```text
# devengo 0.60 (impuesto 0.10), devolver 0.03: 0.005 -> 0.00 y 0.025 -> 0.02 (suma 0.02); el centavo va al ingreso
EVIDENCIA residuo-0.03 · 1.2.01 CxC debe=0.00 haber=0.03 BOB
EVIDENCIA residuo-0.03 · 4.1 ingreso debe=0.03 haber=0.00 BOB
EVIDENCIA residuo-0.03 · SUMA debe=0.03 haber=0.03
```

### Concurrencia (kill-test del candado)
Con el candado de aviso por devengo quitado a propósito, la prueba de paralelo **falla** (las dos mitades calculan 0.00 de impuesto y queda un centavo):
```text
CUConsumoDeComisionDevueltaTest > limite (concurrencia): devengo 0.10 (impuesto 0.01) devuelto en dos mitades de 0.05 EN PARALELO ... FAILED
    org.opentest4j.AssertionFailedError: [L.DIN.BOB.49a50b vuelta 0]
    expected: 0.00
     but was: 0.01
BUILD FAILED in 12s
```
(`evidencia/h1s2-killtest-sin-candado.txt`). Con el candado puesto, la misma prueba pasa (5 vueltas, `h1s2-integracion-junit.xml`). El candado se restauró; `grep -c KILL-TEST` = 0.

### Regresión y gates
```text
./gradlew :servicios:nucleo-financiero:spotlessCheck :servicios:tarifas:spotlessCheck :servicios:nucleo-financiero:test \
  :servicios:nucleo-financiero:integrationTest --tests '*CU24*' --tests '*CUConsumo*' --tests '*Asiento*' \
  :servicios:tarifas:integrationTest --tests '*CU33*' --tests '*CU31*' --continue
exit=0
nucleo-financiero test clases= 35 {'tests': 161, 'skipped': 0, 'failures': 0, 'errors': 0}
nucleo-financiero integrationTest clases= 30 {'tests': 135, 'skipped': 0, 'failures': 0, 'errors': 0}
tarifas integrationTest clases= 13 {'tests': 57, 'skipped': 0, 'failures': 0, 'errors': 0}

./gradlew :servicios:nucleo-financiero:integrationTest --tests '*Arranque*'
exit=0   (ArranqueTest, ArranqueProduccionTest x2, ArranqueRecargaQrTest x3: 6/6)
```
- Base para jOOQ: `postgres:16` en 5433 con `psql -f sql/aplicar.sql` → exit 0.
- Verificación de deriva de esquema (97.2): **SKIP**: no se cambió el esquema (sin DDL, sin migración). La nueva lectura usa columnas existentes de `asiento_contable`.
- Artifact de capturas: ninguno (sin cambio visual).

### Gate de seguridad (90.6)
- Amenaza: un evento repetido o dos réplicas acreditan dos veces la reversa; un evento manipulado devuelve más de lo devengado o en otra moneda; datos de personas en logs.
- Control: marca única por evento en la misma transacción (`Consumidos`); candado por devengo (`AsientoRepositorio.bloquearOrigen`); tope «no más de lo que queda en el mayor»; moneda contrastada con la del devengo; el log lleva solo ids y resultado (`ConsumidorDeComisionDevueltaKafka.alRecibir`). El consumidor no expone endpoint.
- Test: `CUConsumoDeComisionDevueltaTest` (duplicado, excede, otra moneda, paralelo + kill-test).
- Riesgo residual: la autenticidad del productor depende de Kafka (sin firma por mensaje), igual que el resto de consumidores del mayor.

## No cubierto
- `tarifas` y `nucleo-financiero` corriendo juntos, ni con Kafka real: el listener (`@KafkaListener`, bandera `consumo-de-asientos.habilitado`) no se ejercitó contra un broker; el borde se probó con `ConsumerRecord` construido. Pendiente verificar contra el colaborador real (regla 65 §2.5).
- «Apagar el dependido» (98.8.4): si `nucleo-financiero` está caído, el evento queda en Kafka y se consume al volver; no se ejercitó.
- Traza con `correlationId` cruzando los dos servicios (98.8.5): el consumidor toma la cabecera `correlation_id` en el contexto de CU-24, pero no se observó en una traza real.
- Un evento rechazado repetidamente (p. ej. devengo nunca asentado) sigue la política de reintentos y cola muerta del contenedor de Spring Kafka existente; no se ejercitó.
- Regresión completa de `tarifas` (solo CU31 + CU33) y de todos los corredores de `nucleo-financiero` (`webTest`, `testBarrido`) no se corrió.

## Desvíos del plan
- **`total` no decide (corrección registrada en el PLAN):** el plan original rechazaba `total=true` cuando no coincidía con lo que queda. Al diseñar las pruebas se vio que cada devolución es otro agregado del outbox (otra clave → otra partición), así que dos devoluciones del mismo devengo pueden llegar en cualquier orden y ese rechazo dejaría el evento reintentando hasta la cola muerta. Lo que agota se mide por importe contra el mayor; la prueba `fueraDeOrden` lo cubre.
- El esquema `tarifas.comision_devuelta.json` se generó con `scripts/registrar_esquemas.py extraer` (no a mano). El extractor declara `moneda` como **requerida** (sale de `Map.of`); el consumidor igual tolera su ausencia en eventos viejos.
- Archivos de `nucleo-financiero` tocados más allá de los nuevos: `AsientoRepositorio` (dos métodos: `delOrigen`, `bloquearOrigen`), `SobreDeEvento` (método `opcional`), `README.md` (fila del tema consumido). Los dos primeros se avisaron a la sesión de inventario (session_017i5ctAPMoR9XYA3eHbvrwZ) antes de editarlos.
- En `tarifas`: una línea en `CU33DevolverComision` (el campo `moneda`) y una aserción en `CU33CuatroOjosTest`.
- **CI de #971 (head a17bc266):** «Bóveda, seguridad…» falló por SQL concatenado en `CUConsumoDeComisionDevueltaTest` (`suma` y la consulta de la reversa, prohibición 2 de `verificar_seguridad.py`). Corregido: bloques de texto y la columna por lista cerrada con parámetro. `python3 scripts/verificar_seguridad.py` → `TODO OK · 19 aviso(s)`, exit 0, ninguno en archivos de este trabajo (`evidencia/ci-verificar-seguridad.txt`); la clase se re-corrió: 11/11 (`evidencia/h1s2-integracion-rev2.txt`). La regresión de H1.S3 es anterior a este cambio, que solo toca el test.
- **CI de #971, segunda vuelta:** `testBarrido` (tamano-archivo, límite 300 líneas) rechazó `CUConsumoDeComisionDevueltaTest` (392). Se partió sin borrar ni debilitar casos: `BaseDeComisionDevuelta` (armado y helpers, 151) + `CUConsumoDeComisionDevueltaTest` (correctos y límite, 6 casos) + `CUConsumoDeComisionDevueltaRechazosTest` (paralelo, inválidos, evento sin moneda, 5 casos) = los mismos 11. `./gradlew :servicios:nucleo-financiero:spotlessCheck :servicios:nucleo-financiero:testBarrido :servicios:nucleo-financiero:test :servicios:nucleo-financiero:integrationTest --tests '*CUConsumoDeComisionDevuelta*'` → exit 0 (barrido 4/4, 6/6 + 5/5; `evidencia/ci-barrido-y-tests.txt`); `:servicios:tarifas:testBarrido` exit 0; `verificar_seguridad.py` TODO OK. Rama mergeada con `dev` (sin rebase) por pedido de la orquestadora.

## Riesgos residuales y deuda
- **A2 (contabilidad):** el haber de la devolución es 1.2.01 (por cobrar) porque el cobro no está en el mayor. Cuando exista el consumidor de `comision_cobrada` (D caja / H 1.2.01), la devolución de dinero **ya cobrado** va a necesitar su pata de caja (D 1.2.01 / H caja), o 1.2.01 quedaría negativo. Hay que diseñarlos juntos.
- **Deriva de esquemas de eventos en `dev`:** al correr `registrar_esquemas.py extraer`, ~30 esquemas de otros servicios cambian (borrados, agregados, descripciones), sin relación con este trabajo. No se tocaron (fuera de alcance); queda anotado para quien sea dueño del gate de contratos.
- Las devoluciones parciales encuentran sus previas por `origen = (COMISION, devengo)`. Si otro flujo escribiera en el mayor un asiento con ese mismo origen que no sea una devolución, entraría en el cálculo de «lo que queda». Hoy no existe ninguno.

## Decisiones y ambigüedades
- **A1 — Desglose del impuesto en una devolución parcial** (confirmar con Pablo / área tributaria): se tomó el proporcional del devengo (IVA incluido en el precio), HALF_EVEN, con el residuo en la línea mayor. La nota de crédito de `tarifas` no desglosa el impuesto, así que no hay otra fuente.
- **A2 — Cuenta de caja del cobro de comisiones** (confirmar con Pablo / contabilidad): ver Pendiente y Riesgos. No se inventó.
- Diseño: el contra-asiento lo arma `nucleo-financiero` a partir del asiento del devengo que ya tiene, y no `tarifas` en el evento. Así el cambio en `tarifas` queda en una línea (lo que pedía la tarea), y el cálculo usa el estado real del mayor, que es lo que hace posible tomar el remanente sin depender del orden.
