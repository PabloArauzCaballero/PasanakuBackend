# Plan — contra-asiento de la comisión devuelta (s6)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`servicios/nucleo-financiero`, mínimo en `servicios/tarifas` y `contratos/`) · Predecesor: `2026-12-10-dec7-corr-h3`, fila H1.S1.M1 (A MEDIAS, sesión s4, PR #968)
- Rama: `claude/s6-contra-asiento-comision-20261225` desde `dev`
- Resultado observable: cuando `tarifas` ejecuta una devolución de comisión (CU-33) y emite `tarifas.comision_devuelta`, el mayor de `nucleo-financiero` registra UNA vez el contra-asiento de esa devolución (inverso del asiento del devengo, total o proporcional), cuadrado, en la moneda del devengo.
- Kill-test: procesar dos veces el mismo `comision_devuelta` deja dos asientos, o el saldo de 1.2.01 / 4.1 / 2.2.01 del devengo no vuelve a cero tras devolver todo.

## Hechos (descubrimiento)
- Productor: `servicios/tarifas/.../CU33DevolverComision.java` (`autorizar`) emite `tarifas.comision_devuelta` con agregado `devolucion_comision` = id de la devolución (clave Kafka) y carga `{devengoId, monto, motivo, total}`. **No trae moneda** (contrario a 91.1.2) **ni asiento propuesto**.
- Contrato publicado: `contratos/esquemas-eventos/tarifas.comision_devuelta.json` (`additionalProperties: false`).
- El devengo ya entra al mayor: `tarifas.comision_devengada` → `ConsumoDeAsientos` (genérico) con origen `COMISION` / `origenId = devengoId`: D 1.2.01 total / H 4.1 neto / H 2.2.01 impuesto (`AsientoDeComision`).
- `tarifas.comision_cobrada` NO entra al mayor (no hay cuenta de caja de comisiones decidida).
- Contra-asiento existente: `CU24RegistrarAsiento.reversar` (enlaza `asiento_reversa_id`). Idempotencia de consumidor: `Consumidos` (`evento_consumido`, `ON CONFLICT DO NOTHING`, clave única).
- La nota de crédito (`DevolucionRepositorio.emitirNotaDeCredito`) no desglosa impuesto.

## Diseño
- Consumidor dedicado `ConsumoDeComisionDevuelta` (marca en `evento_consumido` + asiento en la MISMA transacción).
- Busca el asiento del devengo (COMISION, devengoId, el primero sin `asiento_reversa_id`) y las devoluciones previas (mismo origen, posteriores).
- Devolución que cubre TODO el devengo y sin previas → `cu24.reversar` (contra-asiento exacto enlazado).
- Parcial → asiento inverso proporcional, mismo origen (COMISION, devengoId), glosa con el id de la devolución. Redondeo HALF_EVEN a 2 decimales por línea; el residuo va a la línea mayor de cada lado. La devolución que agota el devengo toma el **remanente exacto** por cuenta (nada se pierde).
- Moneda: la del devengo en el mayor; si el evento la trae y no coincide, se rechaza.
- Rechazos (sin marcar el evento): devengo todavía no asentado (AP-CU24-06, reintento); monto mayor que lo que queda (AP-CU24-05); monto ≤ 0, con más de 2 decimales, moneda distinta (AP-CU24-07).
- **Corrección del plan (2026-12-25):** `total` NO decide. Cada devolución es otro agregado del outbox (otra clave Kafka): dos devoluciones del mismo devengo llegan en cualquier orden. Lo que agota se mide por importe contra el mayor.
- Contrato: `tarifas` agrega `moneda` (aditivo) y el esquema la declara opcional (compatibilidad con eventos en vuelo).

## Alcance
- IN: consumidor + borde Kafka + lectura en `AsientoRepositorio`; tests contra PostgreSQL real; campo `moneda` en el evento y su esquema.
- OUT: consumidor de `tarifas.comision_cobrada` (falta decidir cuenta de caja); PLAN de dec7-corr-h3 (lo cierra la orquestadora); saldo/pago/retiro/billetera.
- Ambigüedades registradas:
  - A1 · Desglose del impuesto en devolución parcial: supuesto = proporcional al devengo (IVA incluido en precio), HALF_EVEN, residuo a la línea mayor. Confirmar con Pablo / área tributaria.
  - A2 · Lado haber de la devolución = 1.2.01 (inverso del devengo) porque el cobro no está en el mayor. Cuando exista el consumidor de `comision_cobrada` con cuenta de caja, la devolución de dinero cobrado necesita su pata de caja. Confirmar con Pablo (contabilidad).

## H1 — El mayor registra el contra-asiento de la comisión devuelta
**CA:** Dado un devengo asentado, cuando llega `tarifas.comision_devuelta` (una o más veces), entonces el mayor tiene exactamente un asiento por devolución, cuadrado, inverso del devengo, y tras devolver todo los saldos del devengo en 1.2.01/4.1/2.2.01 suman cero.
**DoD:** `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*ComisionDevuelta*'` y `:servicios:nucleo-financiero:test --tests '*ComisionDevuelta*'` en verde; tarifas CU33 en verde; regresión de consumo de asientos en verde; evidencia 91.6 en REPORTE.
**Estado:** HECHO (peldaño TESTED, contra doble de contrato del productor; ver REPORTE)

### H1.S1 — Contrato y productor
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `tarifas` emite `moneda` en `comision_devuelta` y el esquema la declara | el evento escrito en outbox lleva `moneda` | `./gradlew :servicios:tarifas:integrationTest --tests '*CU33*'` → verde | HECHO (32/32; aserción `payload->>'moneda' = 'BOB'` en CU33CuatroOjosTest) |

### H1.S2 — Consumidor en nucleo-financiero
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `ConsumoDeComisionDevuelta` + lectura en `AsientoRepositorio` (correcto: total → reversa; duplicado → un asiento) | mismo evento dos veces = 1 asiento, enlazado al devengo | integrationTest `CUConsumoDeComisionDevueltaTest` → verde | HECHO |
| H1.S2.M2 | Límite: parciales proporcionales + la última toma el remanente; cuadre a cero | 3 devoluciones dejan saldo 0 por cuenta | mismo test, casos límite → verde | HECHO |
| H1.S2.M3 | Inválido: sin devengo, excede, moneda distinta, monto ≤ 0 o con 3 decimales → rechazo sin marca (desvío: «total incoherente» ya no se rechaza, ver REPORTE) | 0 asientos y 0 marcas | mismo test, casos inválidos → verde | HECHO |
| H1.S2.M4 | Borde Kafka `ConsumidorDeComisionDevueltaKafka` (lee cabeceras + clave) | sobre válido se lee; sin cabecera/clave/JSON se rechaza | `:servicios:nucleo-financiero:test --tests '*ComisionDevueltaKafka*'` → verde | HECHO (3/3) |

### H1.S3 — Regresión
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Regresión de consumo de asientos y CU-24 en nucleo | sin rojos | `integrationTest --tests '*CU24*' --tests '*Consumo*'` → verde | HECHO (161 unit + 135 integración + Arranque 6/6) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Kafka real no disponible | No se prueba el transporte | Borde Kafka probado con `ConsumerRecord` construido; declarado |
| `tarifas` y `nucleo` no corren juntos | No hay E2E | Doble de contrato: carga con la forma exacta de `CU33DevolverComision` (regla 65), declarado |
