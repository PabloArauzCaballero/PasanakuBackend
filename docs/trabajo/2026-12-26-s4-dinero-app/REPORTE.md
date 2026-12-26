> **AVANCE: 18 / 18 — 100 %.**

# Reporte — Dinero en la app: cuenta destino, reintentos, recarga sin QR y cuota con código

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/s4-dinero-app-20261226`, sobre `2dd060be4`
- Peldaño de evidencia: `TESTED`. Servidor con base real; la app contra un servidor doble. No se recorrió la app contra los
  servicios levantados juntos ni se tocó TEST.
- Dos cortes para revisar: hasta `e3de82e7b` van 65, 208, 284, 181, 245 y 286. Lo que sigue es la cuota con código.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M3 | Registrar o cambiar la cuenta destino pide el código y cada rechazo dice su motivo | `flutter test test/pasanaku/cuenta_destino_con_codigo_test.dart` | PASS, 13 |
| H1.S1 (servidor) | La misma cuenta registrada seis veces a la vez queda una sola y todos reciben cuál | `integrationTest --tests '*CU18*'` | PASS, 58 ([salida](./evidencia/cu18-servidor.txt)) |
| H2.S1.M1–M4 | Retiro, transferencia, QR y cuenta destino repiten con la misma clave, también tras cerrar la app | `flutter test test/billetera/misma_clave_tras_cerrar_test.dart` | PASS |
| H2.S1.M5 | En el servidor, la misma clave dos veces y a la vez deja un solo asiento | `integrationTest --tests '*CU11*' --tests '*CU12*'` | PASS, 294 |
| H3.S1.M1 | La recarga sin QR dice acreditada, rechazada, vencida o devuelta | `flutter test test/widget/recarga_sin_qr_test.dart` | PASS |
| H4.S1.M1–M2 | Una transferencia igual a una reciente pide confirmar; confirmarla usa la misma clave y el mismo código | `CU12TransferenciaIgualTest`, `transferencia_igual_test.dart` | PASS, 5 y 5 |
| H4.S2.M1 | Servidor de la cuota con código, interruptor en `false` | ver [servidor](./evidencia/servidor-cuota.txt) | PASS |
| H4.S2.M2 | La app pide el código para la cuota; sin respuesta repite el mismo pago | `flutter test test/pasanaku/cuota_con_codigo_test.dart` | PASS, 12 |
| H1.S1.M4, H3.S1.M2 | 78 pantallas miradas en 360, 412 y 768, claro y oscuro | `test/capturas/s4_dinero_…`, `cuota_con_codigo_…` | Sin cortes ni desbordes |
| H5.S1.M1–M3 | Controles de la app, del repo y de Java | [controles](./evidencia/controles.txt) | PASS |

Suite completa de la app con todo adentro: 3255 en verde, 4 saltadas que ya lo estaban.

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- Sin el cambio fallan: 38 pruebas de las piezas 1 a 3, 4 de 5 de la app y 4 de 5 del servidor en la 286, 1 en la cuenta destino a
  la vez y las 12 de la cuota en la app ([app](./evidencia/con-y-sin-el-cambio.txt), [servidor](./evidencia/servidor-cuota.txt)). La que no falla en la 286 es «sin una igual no pregunta».
- Dinero (regla 91.6), asientos, idempotencia, cuadre, reversa y redondeo: [dinero-91-6.txt](./evidencia/dinero-91-6.txt).
- Capturas: no se versionan. Se generan con `bash scripts/test_capturas.sh`; no hay artifact porque los commits llevan `[skip ci]`.

## No cubierto
- La app contra los servicios reales levantados juntos, y un teléfono de verdad.
- El CI de esta rama: no corrió. `lint` y `test:front` del backoffice, tampoco: ahí solo cambió un JSON generado.
- La suite completa con base de `nucleo-financiero` y `aportes` corre al cerrar este reporte; las dirigidas pasan.
- Lector de pantalla a mano; solo las pruebas automáticas de accesibilidad.

## Desvíos del plan
- El servidor de la cuota entró como unión de `f4ba6eaa7` entera. Tomar solo su commit daba 24 choques y perdía arreglos posteriores.
  Por eso llegan además, y conviene revisarlos aparte:
  - el pago por QR en el local no cobra comisión (`QR_COMISION_EN_EL_LOCAL`, por defecto `CERO`);
  - una cuenta nueva espera 24 horas para algunos movimientos;
  - encender el pago automático y comprar en el mercado piden código, sin interruptor;
  - tras recuperar la contraseña se puede pagar la cuota de un grupo anterior, no la de uno posterior;
  - con la cuenta suspendida se puede ver y pagar la cuota;
  - dos restricciones de la base suman propósitos de código y el tarifario suma una fila.
- Tres pruebas web de aportes, nuevas en la base, declaraban el doble de la pieza anterior: se cambió ese doble, como ya hacía la
  rama en las demás. Ninguna aserción cambió.
- Se agregó el arreglo del servidor en la cuenta destino: lo encontró la prueba de «a la vez».

## Riesgos residuales
- **Orden del despliegue:** base y servidor, después la app, y al final el interruptor. La app nueva con el servidor viejo no puede pagar
  la cuota. La app vieja con el servidor nuevo sí, mientras `CUOTA_EXIGIR_SEGUNDO_FACTOR` siga en `false`.
- **286 no tiene interruptor.** Una app vieja recibe AP-CU12-25 y no puede confirmar que es otra.
- La clave de la cuota no se guarda al cerrar la app: no hace falta, porque el servidor no deja pagar dos veces la misma cuota
  (ya pagada, o AP-CU21-18 si está en proceso). La persona sí tendría que pedir otro código.
- Quien paga su cuota desde la app necesita tener su segundo factor activo, también con el interruptor apagado: la app nueva lo
  pide siempre.

## Decisiones y ambigüedades
- Fuera de TEST, la cuenta que verifica un operador no pasa sola a ser la principal: no se cambió. A confirmar con el dueño.
- Con el interruptor apagado, ¿la app nueva tiene que pedir igual el código para la cuota? Supuesto: sí. A confirmar con el dueño.
