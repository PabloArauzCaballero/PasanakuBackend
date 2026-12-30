> **AVANCE: 0 / 12**

# Plan — Cuota por QR externo: cierre antes de poder encenderla

- Fecha: 2026-12-30 · Repo: PasanakuBackend · Predecesor: `claude/cien-qr-cuota-20261230` (bc18ff6782)
- Resultado observable: con el interruptor encendido en una base de prueba, una cuota tiene a lo sumo una orden viva, ningún QR se devuelve para una cuota que ya no se puede pagar, y la app ofrece pagar la cuota por QR.
- Kill-test: pedir QR, pagar con saldo y volver a pedir; si devuelve QR o quedan dos órdenes vivas, no está hecho.

## Alcance
- IN: hallazgos 1 a 3 de la revisión independiente y la pantalla Flutter de la cuota por QR.
- OUT: encender el interruptor, comisión por QR, goldens, el control que depende de Cumplimiento, PR.

## H1 — Cierre de la cuota por QR
**CA:** Dado el interruptor encendido en pruebas, cuando la cuota deja de poder pagarse, entonces no hay QR vivo ni acreditación doble, y la app lo muestra.
**DoD:** pruebas de los servicios tocados, barrido, contratos, generador sin deriva, verificadores, flutter analyze y test.
**Estado:** EN CURSO

### H1.S1 — Pedido repetido (CA: no devuelve QR de una cuota impagable. DoD: `:servicios:aportes:test`)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Pruebas en rojo de los tres casos | fallan sobre bc18ff6782 | `:servicios:aportes:test` en rojo | TODO |
| H1.S1.M2 | Exigir pagable también con orden previa | las tres pasan | `:servicios:aportes:test` | TODO |

### H1.S2 — Una sola orden viva (CA: la base impide dos. DoD: pruebas y generar_ddl sin deriva)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Índice único parcial en el generador | la segunda viva se rechaza | generar_ddl + prueba | TODO |
| H1.S2.M2 | Anular la orden al pagar con saldo o cambiar el pendiente | queda anulada en la misma transacción | `:servicios:aportes:test` | TODO |
| H1.S2.M3 | Carrera saldo contra QR | nunca pagada y con QR vivo | prueba de carrera | TODO |

### H1.S3 — Aviso de pago sobre orden vencida o anulada (CA: la plata no se pierde ni se duplica. DoD: pruebas)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Prueba del comportamiento actual | vencida y anulada documentadas | prueba | TODO |
| H1.S3.M2 | Anulada con cuota pagada no acredita de nuevo | va a plata sin aplicar | prueba | TODO |

### H1.S4 — App Flutter (CA: seis estados; apagado no se ofrece. DoD: flutter analyze y test)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | Contrato y cliente generado al día | la app usa el cliente generado | regenerar | TODO |
| H1.S4.M2 | Pantalla reusando el flujo de QR existente | seis estados | pruebas de widget | TODO |

### H1.S5 — Cierre
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S5.M1 | Verificaciones de CI locales | en verde | salidas en evidencia/ | TODO |
| H1.S5.M2 | Interruptor sigue en false | false en yml y compose | grep | TODO |
| H1.S5.M3 | REPORTE.md | primera línea AVANCE | archivo | TODO |

## Riesgos
| Riesgo | Mitigación |
|---|---|
| Repositorio público | sin datos personales ni detalles reservados |
