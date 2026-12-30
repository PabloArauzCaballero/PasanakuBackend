> **AVANCE: 25 / 25 — 100 %.** Aparte, 2 descartadas: la cuota con código no entra en esta entrega. (H7.S1.M2 cerrada el 2026-12-30 con la suite completa: [salida](evidencia/H7.S1.M2-suite-completa.txt); la sección «A medias» de abajo es del corte anterior.)

# Reporte — Dinero en la app: cuenta destino, reintentos, recarga sin QR y transferencia repetida

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/s4-dinero-app-20261226`, sobre `2dd060be4`
- Peldaño de evidencia: `TESTED`. Servidor con base real; la app contra un servidor doble. No se recorrió la app contra los
  servicios levantados juntos ni se tocó TEST.
- Se revisa y se une el commit de esta línea, **no la punta de la rama**: la punta lleva además la cuota.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M3 | Registrar o cambiar la cuenta destino pide el código y cada rechazo dice su motivo | `flutter test test/pasanaku/cuenta_destino_con_codigo_test.dart` | PASS, 15 |
| H1.S1 (servidor) | La misma cuenta registrada seis veces a la vez queda una sola | `integrationTest --tests '*CU18*'` | PASS, 60 |
| H2.S1.M1–M4 | Retiro, transferencia, QR y cuenta destino repiten con la misma clave, también tras cerrar la app | `flutter test test/billetera/misma_clave_tras_cerrar_test.dart` | PASS, 27 |
| H2.S1.M5, H4.S1.M1 | En el servidor, la misma clave dos veces y a la vez deja un solo asiento | `integrationTest --tests '*CU12*'` | PASS, 155 |
| H3.S1.M1 | La recarga sin QR dice acreditada, rechazada, vencida o devuelta | `flutter test test/widget/recarga_sin_qr_test.dart` | PASS |
| H4.S1.M2 | Una transferencia igual a una reciente pregunta siempre; confirmarla usa la misma clave y el mismo código | `flutter test test/billetera/transferencia_igual_test.dart` | PASS, 5 |
| H6.S1.M1–M2 | El mismo número con otro banco, tipo o moneda se rechaza con motivo; la app muestra lo que devolvió el servidor | `integrationTest --tests '*MismoNumero*'` y la prueba de la app | PASS, 2 |
| H6.S1.M3 | Un retiro solo sale con un toque en esa visita | la prueba de H2 | PASS |
| H6.S1.M4–M5, M7 | El servidor guarda la clave avisada: sin `esOtro` no se ejecuta, y `esOtro` vale solo si se avisó | `integrationTest --tests '*TransferenciaIgual*'` | PASS, 8 |
| H6.S1.M6 | Una respuesta de otra operación o de otra persona no borra la guardada | `flutter test test/dominio/operacion_que_termina_test.dart` | PASS, 3 |
| H7.S1.M1 | Una cuenta rechazada se corrige volviendo a registrarla, con código nuevo, y va a revisión | `integrationTest --tests '*CorregirUnaRechazada*'` | PASS, 4 ([con y sin el cambio](./evidencia/corregir-una-rechazada.txt)) |
| H1.S1.M4, H3.S1.M2 | Pantallas miradas en 360, 412 y 768, claro y oscuro | `test/capturas/s4_dinero_capturas_test.dart` | Sin cortes ni desbordes |
| Los dos servicios | Unitarias, web y contrato: `entregas` 109, 128 y 9; `nucleo-financiero` 293, 246 y 30 | `test`, `webTest`, `contractTest` | PASS, 0 fallos |
| H5.S1.M1–M3 | Controles de la app, del repo y de Java | [controles](./evidencia/controles.txt) | PASS |

Hasta H6, suite completa de la app: 3251 en verde, 4 saltadas que ya lo estaban. Suite entera con base real (`integrationTest`): `entregas` 315 y
`nucleo-financiero` 1348, 0 fallos y 0 saltadas.

## A medias
### H7.S1.M2 — Textos de la app para la cuenta rechazada
- Qué anda: la prueba de cuenta destino pasó con 16, antes de acortar el aviso; las pantallas se miraron en 360, 412 y 768, claro y
  oscuro, y el aviso acortado se lee entero.
- Qué no anda: no hay un fallo conocido. La suite completa se detuvo en 1911 en verde, con tres archivos que no llegaron a cargar.
- Qué falta exactamente: correr la suite completa de la app, `verificar_boveda.py` y `verificar_criterios.py` sobre este cambio.
- Dónde quedó: en el commit de esta línea; `dart analyze` no da avisos.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H4.S2.M1–M2 | DESCARTADO en esta entrega | La cuota con código: decide la persona dueña. El trabajo quedó en `811240c82` |

## Evidencia
- Cada arreglo de la revisión tiene una prueba en rojo sin él: [arreglos-de-la-revision.txt](./evidencia/arreglos-de-la-revision.txt).
- Las piezas originales, con y sin el cambio: [con-y-sin-el-cambio.txt](./evidencia/con-y-sin-el-cambio.txt).
- Dinero (regla 91.6), asientos, idempotencia, cuadre, reversa y redondeo: [dinero-91-6.txt](./evidencia/dinero-91-6.txt).
- Capturas: no se versionan y no hay artifact, porque los commits llevan `[skip ci]`. Se generan con la prueba de capturas.

## No cubierto
- La app contra los servicios reales levantados juntos, y un teléfono de verdad.
- El CI de esta línea: no corrió. Tampoco `lint` y `test:front` del backoffice: ahí solo cambió un JSON generado.
- Lector de pantalla a mano; solo las pruebas automáticas de accesibilidad.

## Desvíos del plan
- La primera versión se dio por cerrada y la revisión la reabrió: se agregó H6.
- La cuota salió de esta línea.
- Una prueba de la app decía que, si la igual ya se había mostrado, no se volvía a preguntar. La revisión pidió preguntar siempre: ahora
  exige la pregunta.
- Tres pruebas web de `entregas` declaran el banco en su doble, porque la respuesta suma ese dato.

## Riesgos residuales
- **App ya instalada y la 286:** no conoce AP-CU12-25 y ofrece «Comprobar». Repetir esa clave no mueve plata nunca, pero desde esa
  versión no se puede confirmar que es otra. Hay que actualizar, o salir, volver a entrar para que la app vea que no salió y hacer una
  nueva pasados los cinco minutos. No tiene interruptor.
- **Orden del despliegue:** primero el servidor, después la app. La app nueva con el servidor viejo no recibe el banco registrado y
  muestra solo el número enmascarado.
- **Una cuenta con el banco equivocado** se corrige desde la app solo si está rechazada. Mientras está pendiente o en revisión hay que
  esperar la decisión, o usar otra cuenta.
- Las claves avisadas se guardan en `respuesta_idempotente`, sin cambio de esquema. Ese registro no se puede purgar antes de su
  vencimiento.
- Observaciones de la revisión, para otro trabajo:
  - M3: `duda_anterior` reconoce una operación pendiente por importe y hora; conviene reconocerla por su clave. Anterior a este cambio.
  - B1: el texto de recarga vencida se decide con el reloj del teléfono; conviene usar el estado del servidor. Si después se acredita,
    la pantalla se corrige.
  - B2: la evidencia de cuenta no se marca como usada en `entregas` dentro de su vigencia; sirve solo para el mismo cambio. Anterior a
    este cambio.

  - `esOtro` repetido con una clave nueva: cada clave tiene su propio aviso y su propia confirmación.
  - `respuesta_idempotente` no se limpia por fecha de registro, sino por vencimiento.
  - El concepto de la transferencia no entra en la huella: cambiarlo no la hace otra.

## Decisiones y ambigüedades
- Fuera de TEST, la cuenta que verifica un operador no pasa sola a ser la principal: no se cambió. A confirmar con el dueño.
- El mismo número con otro banco se rechaza en vez de crear otra cuenta: la base no admite dos veces el mismo número por persona y
  cambiarlo era tocar el esquema. A confirmar con el dueño.
