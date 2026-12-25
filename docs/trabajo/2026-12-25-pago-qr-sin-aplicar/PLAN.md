# Plan — Todo pago QR confirmado queda registrado (condición 74)

- Fecha: 2026-12-25 · Rama: `claude/e6-observabilidad-proveedores-20261225-h14` · Predecesor: dev con los PR de `aportes` de E1 (#1061 y su pila)
- Resultado observable: si la pasarela confirma un pago y no se puede acreditar a la cuota, la plata figura en el libro y en la pantalla de Tesorería. Si la cuota todavía se debe, se aplica sola.
- Kill-test: un aviso firmado sobre una orden vencida. Hoy queda DESCARTADO, sin pago, asiento ni caso.

## Alcance
- IN: `aportes` (registro, aplicación automática, resolución entre dos personas), el asiento en `nucleo-financiero`, la pantalla de Tesorería y los pactos con `notificaciones`.
- OUT: el aviso a la persona (E12). A dónde vuelve la plata que no corresponde a la cuota (espera al usuario): queda apagado. La devolución de una cuota ya acreditada (E15, su -h7).

## Decisiones
| Decisión | Por qué |
|---|---|
| Todo pago que no se acredita en el momento se registra primero, con su asiento; aplicarlo es un paso aparte | Así ningún rechazo posterior puede hacer desaparecer la plata |
| El asiento lo propone `aportes` y lo escribe núcleo: custodia contra `PAGOS_POR_APLICAR` (pasivo) | Es plata que le debemos a alguien. La cuenta se acordó con E15; el código lo confirma Contabilidad |
| Al aplicarlo se reversa ese asiento y sale el cobro de siempre | Un solo camino para acreditar una cuota |
| Un pago tardío se acredita igual que uno en término, sin preguntar la deuda con el fondo | Corregido al ejecutar: el plan decía «con deuda no se aplica solo». El reparto de D22 no está conectado para ningún QR; frenar solo los tardíos dejaba dos reglas para la misma plata |
| Dos avisos con distinto identificador son dos pagos | La pasarela no manda otro dato. Si era una repetición, Tesorería lo anula entre dos personas |

## H1 — Ningún pago confirmado se pierde
**CA:** Dado un aviso con firma válida, cuando no se puede acreditar, entonces queda registrado una sola vez con su asiento, y se aplica solo si la cuota se debe. **DoD:** abajo. **Estado:** HECHO

SIMULACION-65 (la pasarela real no existe; el aviso a la persona es de E12): aceptado = pago tardío firmado con la cuota pendiente. limite = repetido, dos pagos a la vez, orden vencida en el mismo
instante. invalido = monto distinto, orden inexistente, sin importe legible, firma mala.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir la falla | El aviso firmado sobre una orden vencida no deja rastro | servicio real | HECHO |
| H1.S2.M1 | Tabla `pago_sin_aplicar` y su historial | Una fila por aviso; estados que solo avanzan | base real | HECHO |
| H1.S2.M2 | Registrar en vez de descartar | Vencida, ya pagada, monto distinto, orden inexistente: una fila cada una | prueba con base | HECHO |
| H1.S2.M3 | Aplicar solo si la cuota se debe | Un pago, un cobro | prueba con base | HECHO |
| H1.S2.M4 | Carreras: repetido, tarde contra otro pago | Nunca se cobra dos veces ni se pierde | prueba de concurrencia | HECHO |
| H1.S3.M1 | Asiento y contra-asiento en el libro | Cuadran, una vez, en cualquier orden de llegada | prueba en núcleo | HECHO |
| H1.S4.M1 | Resolver entre dos personas | Quien propone no aprueba; devolver está apagado | web y base real | HECHO |
| H1.S4.M2 | Pantalla de Tesorería | Lista, propuesta y aprobación, con sus estados | capturas en tres anchos y dos temas | HECHO |
| H1.S5.M1 | Pactos con E12 y eventos | Los eventos cumplen el pacto | prueba de contrato | HECHO |
| H1.S6.M1 | Solo un aviso que confirma el pago mueve dinero (hallado en el recorrido) | Un rechazo firmado no acredita ni asienta | prueba con base y servicio real | HECHO |
| H1.S6.M2 | Suites, guardias, recorrido real, reporte y PR | En verde | suites | HECHO |

## Riesgos
| Riesgo | Mitigación |
|---|---|
| Choque con los PR abiertos de `aportes` | La rama parte de ellos; entra después |
| Aplicar solo a una cuota que el fondo ya cubrió | Es el mismo riesgo de un QR en término: lo resuelve D22, que sigue pendiente (ver REPORTE) |
