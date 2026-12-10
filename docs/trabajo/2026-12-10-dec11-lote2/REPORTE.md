> **AVANCE: 3 / 3 filas del lote (H1.S2.M9, H1.S1.M5, H1.S2.M4) — 100 %. Peldaño: TESTED (integración con PostgreSQL real y Testcontainers; sin E2E ni Kafka real).**

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec11-lote2-20261210`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| l3l5 H1.S2.M9 | tarifas 5.0.0 sin descuento: contrato, cálculo, cotización y devengo; `monto_descuento` ya no se escribe; DROP declarado en `CONTRAER_L5M14` (no aplicado) | `./gradlew :servicios:tarifas:test webTest integrationTest` | PASS 83/89/197 · `evidencia/tarifas-*.txt` |
| dec6 H1.S1.M5 | espejo de la anterior | idem | PASS |
| mayor H1.S2.M4 | cobertura, pago de deuda, recargo/anulación y castigo llegan al mayor | `./gradlew :servicios:garantia:test integrationTest :servicios:nucleo-financiero:integrationTest --tests '*CU24*'` | PASS garantia 127+205, nucleo 60 · `evidencia/garantia-nucleo.txt` |

Gates: `verificar_criterios.py` sin divergencias, `verificar_matriz_negativa.py` 0 huecos, `verificar_boveda.py` OK, `testBarrido` BUILD SUCCESSFUL, generadores sin diff.

## Evidencia 91.6 (movimientos del fondo)
- Asientos: cobertura `D FONDO/H POZO` + `D CXC/H FONDO` = 500.00/500.00; pago `D CAJA/H CXC`; recargo `D CXC/H POZO`; castigo `D FONDO/H CXC` (todos cuadrados, `CU24MovimientosDelFondoEventosTest`).
- Idempotencia: cada evento dos veces → 2.º `DUPLICADO`, un solo asiento (`consumido 2 veces -> asientos=1`).
- Cuadre: saldo desde el mayor (`movimiento_contable`) comparado con lo esperado en cada test.
- Reversa: `recargo_anulado` → contra-asiento; cuenta por cobrar `-103.50 → +12.00 → -103.50`, 2 asientos del hecho, el original intacto.
- Redondeo: el mayor no redondea; el importe llega exacto de garantia (un centavo `0.01` se asienta entero).

## A medias
Ninguna.

## Pendiente
APORTE_PERIODICO, CONSTITUCION, RENDIMIENTO, EJECUCION_AVAL: sin emisor en `garantia`, no hay hecho que asentar.

## No cubierto
- Kafka real y E2E del camino garantia→nucleo (los eventos se probaron como dobles de contrato, regla 65; falta la integración real con el consumidor encendido).
- Prueba de caída del dependido y traza con `correlationId` (98.8.4/5).
- DROP de `monto_descuento`: no aplicado (TEST: `psql -c "SELECT count(*) FROM tarifas.devengo_comision WHERE monto_descuento <> 0"` debe dar 0).

## Desvíos del plan
Se reescribieron los tests que probaban el rechazo `AP-CU30-06` / `AP-CU31-05` (ya no existe ese camino: el contrato devuelve 400); quedan sustituidos por `ComisionesControllerWebTest` (400), `ComisionSinDescuentosResilienciaTest` y una prueba de reflexión sobre `EntradaDevengo`.

## Riesgos residuales
Las cuentas lógicas del modelo A no tienen código del plan: con el consumo encendido los eventos se rechazan hasta que contabilidad lo confirme.

## Decisiones y ambigüedades (confirmar con Pablo)
1. El segmento CU-36 no altera el porcentaje de la comisión (D21).
2. `fondo_cerrado` asienta solo el castigo; la devolución la asienta `fondo_devuelto` (CU-29) para no duplicar.
3. Mapeo de cuentas lógicas del modelo A: contabilidad.
