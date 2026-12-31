> **AVANCE: 12/12**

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
**Estado:** HECHO (con el interruptor apagado; lo que falta para encender está en REPORTE.md)

### H1.S1 — Pedido repetido (CA: no devuelve QR de una cuota impagable. DoD: `:servicios:aportes:test`)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Pruebas en rojo de los tres casos | fallan sobre bc18ff6782 | `:servicios:aportes:test` en rojo | HECHO |
| H1.S1.M2 | Exigir pagable también con orden previa | las tres pasan | `:servicios:aportes:test` | HECHO |

### H1.S2 — Una sola orden viva (CA: la base impide dos. DoD: pruebas y generar_ddl sin deriva)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Índice único parcial en el generador | la segunda viva se rechaza | generar_ddl + prueba | HECHO |
| H1.S2.M2 | Anular la orden al pagar con saldo o cambiar el pendiente | queda anulada en la misma transacción | `:servicios:aportes:test` | HECHO |
| H1.S2.M3 | Carrera saldo contra QR | nunca pagada y con QR vivo | prueba de carrera | HECHO |

### H1.S3 — Aviso de pago sobre orden vencida o anulada (CA: la plata no se pierde ni se duplica. DoD: pruebas)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Prueba del comportamiento actual | vencida y anulada documentadas | prueba | HECHO |
| H1.S3.M2 | Anulada con cuota pagada no acredita de nuevo | va a plata sin aplicar | prueba | HECHO |

### H1.S4 — App Flutter (CA: seis estados; apagado no se ofrece. DoD: flutter analyze y test)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | Contrato y cliente generado al día | la app usa el cliente generado | regenerar | HECHO |
| H1.S4.M2 | Pantalla reusando el flujo de QR existente | seis estados | pruebas de widget | HECHO |

### H1.S5 — Cierre
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S5.M1 | Verificaciones de CI locales | en verde | salidas en evidencia/ | HECHO |
| H1.S5.M2 | Interruptor sigue en false | false en yml y compose | grep | HECHO |
| H1.S5.M3 | REPORTE.md | primera línea AVANCE | archivo | HECHO |

### H1.S6 — Unión con `dev` y hallazgos de la revisión (rama `claude/f1-qr-cierre-20261230`)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S6.M1 | Unir con `dev` | quedan R-BIL-65 y R-BIL-66; generados al día | `scripts/regenerar.sh --rapido`, `verificar_boveda.py` | HECHO |
| H1.S6.M2 | Orden PAGADA con resto por pagar | la app libera la clave, dice cuánto falta y deja pedirlo | `flutter test` de la cuota por QR, en rojo antes | HECHO |
| H1.S6.M3 | QR vivo con el período cerrado | queda como pregunta al dueño, sin cambiar código | REPORTE.md | HECHO |
| H1.S6.M4 | Base de `dev` con órdenes repetidas actualizada igual que nueva | 0 diferencias, sin perder filas | `scripts/ci/esquema_sobre_base_existente.sh origin/dev` con choques sembrados | HECHO |
| H1.S6.M5 | Verificaciones de cierre | en verde | salidas en `evidencia/` | HECHO |

## Riesgos
| Riesgo | Mitigación |
|---|---|
| Repositorio público | sin datos personales ni detalles reservados |

## Trabajo que apareció en el camino (dentro de las microtareas de arriba)
- El servidor no decía si el cobro estaba apagado: campo aditivo `cuotaPorQrDisponible` (aportes 5.5.0), en H1.S4.M1.
- La rama de partida tenía `SalidasDeDineroContratoTest` en rojo (ruta del QR sin declarar): declarada, en H1.S5.M1.
- `dev` ya usa R-BIL-65: la regla nueva es **R-BIL-66**.

## Evidencia por microtarea
`evidencia/h1-rojo-pedido-repetido.txt` (M1) · `h1-verde-servidor.txt` (S1, S2, S3) · `h1-correccion-ordenes-repetidas.txt` (S2.M1) ·
`cierre-flutter.txt` (S4) · `cierre-gradle.txt`, `cierre-verificadores.txt`, `cierre-base-actualizada.txt` (S5).
