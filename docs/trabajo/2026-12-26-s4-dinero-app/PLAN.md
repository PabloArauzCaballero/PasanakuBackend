# Plan — Dinero en la app: cuenta destino, reintentos, recarga sin QR y cuota con código

- Fecha: 2026-12-26 · Repos afectados: PasanakuBackend · Predecesor: `claude/f1-tanda-dos-servidor-20261226` en `2dd060be4`
- Resultado observable: quien usa la app registra o cambia su cuenta de cobro con su código; repetir un retiro, una
  transferencia, un pago con QR o una cuenta es siempre la misma operación, aunque se cierre la app; una recarga sin QR dice
  cómo terminó; la cuota y la transferencia repetida se confirman.
- Kill-test: mandar un retiro, perder la respuesta, cerrar la app y volver a pedirlo: si la segunda `Idempotency-Key` es otra,
  esto no está hecho.
- Skills leídas: `movil-flutter`, `idempotencia-reintentos`, `flutter-testing`, `flutter-development`,
  `pasanaku-ui-componentes`, `pasanaku-app-movil-ux`, `money-movement-safety`.

## Alcance
- IN: condiciones 65, 208, 284, 181, 245; la cuota con código (servidor de `f4ba6eaa7` más su app); 286 (servidor de
  `0c9c8e696` más su app).
- OUT: la compra a un aliado (ya cumple 284), lo que ya resuelve el servidor en la base, despliegue y variables de TEST,
  fusiones y PR.
- Ambigüedades registradas:
  - «Cambiar la cuenta» es que la cuenta nueva pase a ser donde se cobra. Una cuenta nueva la designa la validación de TEST;
    volver a una que ya estaba verificada la designa la app, con código. Fuera de TEST, la que verifica un operador no pasa sola
    a principal: supuesto, eso no se cambia acá. A confirmar con el dueño.

## Lo que ya había (base `2dd060be4`)
- Entregas 6.x ya exige el código al registrar y al designar; la app no lo manda: hoy registrar una cuenta termina en AP-CU18-17.
- Transferencia y QR guardan la clave antes de mandar, pero al volver no la usan otra vez. El retiro no guarda nada.
- El servidor devuelve el primer resultado para la misma clave en las tres operaciones, antes de gastar la evidencia.
- Una recarga sin QR muestra un texto fijo de «pendiente».

## H1 — La cuenta destino pide el código (65 y 208)
**CA:** Dado que registro o cambio la cuenta donde cobro, cuando la guardo, entonces la app me muestra la cuenta enmascarada y me
pide el código antes de cambiar nada, y si se rechaza me dice el motivo sin perder lo escrito.
**DoD:** pruebas dirigidas en verde, en rojo sin el cambio, pantallas miradas.
**Estado:** HECHO

### H1.S1 — Registro y cambio con código
**CA:** ninguna cuenta se registra ni se designa sin evidencia cuando el servidor dice que hay que confirmar.
**DoD:** `flutter test test/pasanaku`
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Preparar, confirmar y registrar con la ligadura del servidor | El registro lleva `evidenciaMfa`; sin código no se registra | `flutter test test/pasanaku/cuenta_destino_con_codigo_test.dart` → verde | HECHO |
| H1.S1.M2 | Volver a una cuenta ya verificada la designa principal, con código | Se llama a `/principal` con la evidencia de esa cuenta | mismo archivo → verde | HECHO |
| H1.S1.M3 | Cada rechazo de CU-18 dice su motivo y va a su campo | Un texto propio por código | mismo archivo → verde | HECHO |
| H1.S1.M4 | Pantallas miradas en 360, 412 y 768, claro y oscuro | Sin cortes ni desbordes | capturas miradas | HECHO |

## H2 — Reintentar es siempre la misma operación (284 y 181)
**CA:** Dada una operación de dinero sin respuesta, cuando cierro la app y la repito igual, entonces sale con la misma clave.
**DoD:** pruebas dirigidas en verde y en rojo sin el cambio.
**Estado:** HECHO

### H2.S1 — La clave sobrevive al cierre
**CA:** retiro, transferencia y QR guardan clave y contenido antes de mandar y los recuperan; se borran solo con respuesta definitiva.
**DoD:** `flutter test test/billetera/misma_clave_tras_cerrar_test.dart`
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Retiro | Misma clave tras reabrir; otra si cambia el monto | `flutter test test/billetera/misma_clave_tras_cerrar_test.dart` → verde | HECHO |
| H2.S1.M2 | Transferencia | Ídem | mismo archivo → verde | HECHO |
| H2.S1.M3 | Pago con QR | Ídem | mismo archivo → verde | HECHO |
| H2.S1.M4 | Cuenta destino | Tras perder la respuesta no se registra dos veces ni pide otro código | `flutter test test/pasanaku/cuenta_destino_con_codigo_test.dart` → verde | HECHO |
| H2.S1.M5 | Repetición en el servidor con base real | La misma clave dos veces y a la vez deja un solo asiento | pruebas de nucleo-financiero → verde | HECHO |

## H3 — La recarga sin QR dice cómo terminó (245)
**CA:** Dada una recarga sin QR, cuando termina, entonces la pantalla dice acreditada, rechazada o vencida, sin salir y volver.
**DoD:** prueba dirigida en verde y en rojo sin el cambio; pantallas miradas.
**Estado:** HECHO

### H3.S1 — Seguir la orden
**CA:** la pantalla usa el mismo seguimiento que la recarga con QR.
**DoD:** `flutter test test/widget/recarga_sin_qr_test.dart`
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Seguimiento y cierre sin QR | Cada estado muestra su cierre | `flutter test test/widget/recarga_sin_qr_test.dart` → verde | HECHO |
| H3.S1.M2 | Pantallas miradas | Sin cortes en 360, 412 y 768, claro y oscuro | capturas miradas | HECHO |

## H4 — La cuota con código y la transferencia repetida (PR #1197 y 286)
**CA:** Dado que pago una cuota o mando lo mismo dos veces, cuando confirmo, entonces la app pide el código o avisa; servidor y
app llegan juntos, con el interruptor en su valor seguro.
**DoD:** pruebas de app y de servidor con base real en verde.
**Estado:** HECHO

### H4.S1 — Transferencia igual a una reciente (286)
**CA:** la segunda igual no sale sin confirmar, y confirmarla no pide otro código.
**DoD:** `CU12TransferenciaIgualTest` y la prueba de la app
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Traer `0c9c8e696` | Compila y sus pruebas pasan con base real | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*TransferenciaIgual*'` → 8 pruebas, 0 fallos | HECHO |
| H4.S1.M2 | App: AP-CU12-25 pregunta y repite con `esOtro` | Misma clave y misma evidencia | `flutter test test/billetera/transferencia_igual_test.dart` → verde | HECHO |

### H4.S2 — Pagar la cuota con código
**CA:** la cuota pide el código ligado a esa cuota y su importe; con el interruptor apagado, la app vieja sigue pagando.
**DoD:** pruebas de aportes, identidad y nucleo-financiero con base real y la prueba de la app
**Estado:** DESCARTADO en esta entrega: lo decide la persona dueña (avisó la coordinación el 2026-12-26). El trabajo queda en `811240c82`, que no
forma parte de esta línea.

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S2.M1 | Traer el servidor de `f4ba6eaa7` | Compila y sus pruebas pasan con base real | pruebas de los tres servicios → verde | DESCARTADO |
| H4.S2.M2 | App: el código de la cuota | El pago lleva la evidencia y la misma clave al repetir | `flutter test test/pasanaku/cuota_con_codigo_test.dart` → verde | DESCARTADO |

## H5 — Controles y reporte
**CA:** los controles pedidos corren y su resultado queda escrito.
**DoD:** `REPORTE.md` con la salida de cada uno.
**Estado:** HECHO

### H5.S1 — Controles
**CA:** todos en verde o declarados.
**DoD:** salidas en `evidencia/`
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Controles de la app | Sin avisos | `dart format`, `dart analyze --fatal-infos`, `verificar_frontend.py movil` → 0 | HECHO |
| H5.S1.M2 | Controles del repo | Sin divergencia | `regenerar.sh`, `verificar_boveda.py`, `verificar_criterios.py` → 0 | HECHO |
| H5.S1.M3 | Controles de Java, si se tocó | Verde | `spotlessCheck`, `testBarrido` → 0 | HECHO |

## H6 — Arreglos de la revisión de `e3de82e7b`
**CA:** Dado cada punto de la revisión, cuando se repite su caso, entonces el resultado es el correcto y hay una prueba que falla sin
el arreglo.
**DoD:** `evidencia/arreglos-de-la-revision.txt`: cada prueba en rojo sin su arreglo y en verde con él.
**Estado:** HECHO

### H6.S1 — Los arreglos
**CA:** los seis puntos cerrados, sin aflojar pruebas.
**DoD:** suite de la app, `*CU18*` y `*CU12*` con base real, web y contrato de los dos servicios
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H6.S1.M1 | A1, servidor: el mismo número con otros datos | AP-CU18-19 al preparar y al registrar, aunque sea la principal; no cambia nada | `integrationTest --tests '*MismoNumero*'` → 2, 0 fallos | HECHO |
| H6.S1.M2 | A1, app: mostrar lo que devolvió el servidor | La hoja y la cuenta guardada llevan el banco del servidor | `flutter test test/pasanaku/cuenta_destino_con_codigo_test.dart` → verde | HECHO |
| H6.S1.M3 | A2: solo cuenta el desafío vigente | Ningún retiro sale sin un toque en esa visita | `flutter test test/billetera/misma_clave_tras_cerrar_test.dart` → verde | HECHO |
| H6.S1.M4 | A3: AP-CU12-25 siempre pregunta | Nunca se manda `esOtro` sin contestar por esa transferencia | `flutter test test/billetera/transferencia_igual_test.dart` → verde | HECHO |
| H6.S1.M5 | A4 y M1: el servidor guarda la clave avisada | Sin `esOtro` no se ejecuta nunca; `esOtro` vale solo para una clave avisada | `integrationTest --tests '*TransferenciaIgual*'` → 8, 0 fallos | HECHO |
| H6.S1.M6 | M2: terminar compara la operación | Una respuesta de otra operación o de otra persona no borra la guardada | `flutter test test/dominio/operacion_que_termina_test.dart` → 3 en verde | HECHO |
| H6.S1.M7 | B3: el DoD de la 286 corre sus pruebas | Usa `integrationTest` y dice cuántas | mismo comando de H6.S1.M5 → 8 | HECHO |

## H7 — Corregir una cuenta rechazada
**CA:** Dado que me rechazaron la cuenta por un dato mal cargado, cuando la registro de nuevo corregida y con mi código, entonces es la
misma cuenta con los datos nuevos y va a revisión.
**DoD:** pruebas de `entregas` con base real, suite de la app y controles
**Estado:** HECHO

### H7.S1 — Servidor y app
**CA:** solo cambia una RECHAZADA; las demás siguen con AP-CU18-19.
**DoD:** los comandos de la tabla
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H7.S1.M1 | Servidor: volver a registrar una RECHAZADA la corrige y pide revisión | Código nuevo, misma cuenta, enfriamiento intacto, una sola gana a la vez | `integrationTest --tests '*CorregirUnaRechazada*'` → 4, 0 fallos | HECHO |
| H7.S1.M2 | App: textos que dicen qué se puede hacer | La rechazada se corrige ahí mismo; el aviso no se corta | suite completa de la app → verde | HECHO — 2026-12-30: suite completa de la app 3462 en verde, 4 saltadas que ya lo estaban, 0 fallas; `verificar_boveda.py` y `verificar_criterios.py` en verde → `evidencia/H7.S1.M2-suite-completa.txt` |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Traer `f4ba6eaa7` suma cambios que no son de la cuota | Más para revisar | Va en commits aparte, después de `e3de82e7b`; el reporte los lista |
| Sin Docker en esta máquina | Las pruebas con base real no arrancan | Probar con un demonio propio o con el PostgreSQL instalado |
| La hora de corte (23:00 de Bolivia) | H4 puede no llegar | Va último y entra entero o no entra |
