# Reporte — E2: cargar, pagar, retirar e inicio rápido en la app

> **AVANCE: 47 / 48 — 97,9 %.** El escaneo de secretos de #980 sigue en rojo: marca la clave de ejemplo pública del RFC 6455 en un commit viejo (no es un secreto). Se resuelve con una rama nueva sin ese commit, que espera permiso para subirse. La app se recorrió contra el servidor real de E1 levantado en el contenedor, sin parches. **Necesita la parte de E1 con identidad 2.7.0, que todavía no tiene PR:** con #976 y #991 solos, pagar y transferir fallan al pedir el código. **Este cambio va después del de E1:** pagar por QR y retirar necesitan su nucleo-financiero 3.0.0. No se probó en un teléfono, con la cámara ni en TEST.

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e2-app-dinero-20261225` (desde dev a1839f59)
- Peldaño de evidencia: `TESTED` en la app (pruebas dirigidas, regresión, goldens y capturas miradas; servidor simulado). `VERIFIED` en el nginx (servidor real, gateway simulado) y en la bandera de la web (dos builds abiertas en Chromium). El trabajo queda en el más bajo: `TESTED`.

## Completado
| ID | Qué se logró | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | Inicio muestra Cargar, Pagar, Retirar y Aportar; cada una abre su ruta | `flutter test test/billetera/acciones_de_inicio_test.dart` | PASS |
| H1.S1.M2 | «Simular carga» desde la primera pantalla de Cargar, sin generar QR, rotulada «Entorno de prueba»; acredita por el camino del servidor | `flutter test test/billetera/simular_carga_test.dart` | PASS |
| H1.S1.M3 | Acceso a «Simular carga» en Inicio, solo con la bandera | misma suite | PASS |
| H1.S1.M4 | `ARG PAGOS_DE_PRUEBA=false`; apagado, el texto ni siquiera está en el binario | dos builds web y `grep` | PASS · `evidencia/bandera-web.txt` |
| H1.S2.M1–M3 | Sin identidad verificada las acciones siguen; al tocarlas se dice para qué se pide, qué falta, y se lleva a completarlo | `flutter test test/identidad/identidad_requerida_test.dart test/unidad/acceso_a_rutas_test.dart` | PASS |
| H2.S1.M5 | Pagar por QR pide siempre el segundo factor, ligado a ese QR, billetera, importe y clave (contrato 3.0.0). Ante un corte se comprueba con la misma evidencia y clave | `flutter test test/billetera/pagar_con_qr_test.dart` | PASS |
| H2.S1.M1–M4 | Pagar a un negocio: el escáner distingue invitación, cobro y QR de banco; negocio e importe antes de autorizar; comprobante con saldo releído | `flutter test test/billetera/pagar_con_qr_test.dart test/widget/pantalla_escanear_test.dart` | PASS |
| H3.S1.M1–M4 | Inicio pide 17 llamadas en vez de 18; la próxima cuota aparece a los 450 ms en vez de 1500 | `flutter test test/rendimiento/latencia_de_inicio_test.dart` | PASS · `evidencia/latencia.txt` |
| H4.S1.M1–M4 | Retirar a la cuenta guardada, sin identificador; costo antes de confirmar; solicitado, en proceso, acreditado, rechazado o devuelto; sin cuenta, la registra y vuelve | `flutter test test/widget/pantalla_retirar_test.dart test/billetera/seguimiento_de_retiro_test.dart test/contrato/contrato_del_retiro_test.dart` | PASS |
| H5.S1.M1–M3 | nginx: un año solo para lo que lleva huella; el resto revalida; el WebSocket del chat pasa | `bash apps/movil/docker/probar-nginx.sh` | PASS · `evidencia/nginx.txt` (antes: 6 fallas) |
| H6.S1.M1 | Formato, análisis y gate de frontend | ver Evidencia | PASS |
| H6.S1.M2 | Regresión de la app, accesibilidad incluida | ver Evidencia | PASS |
| H6.S1.M3 | 126 capturas en 3 anchos y 2 temas, miradas y corregidas | `evidencia/critica-visual.md` | sin P0 ni P1 propio abierto |
| H6.S1.M5 | Goldens que cambiaban a propósito, regenerados en Linux | `flutter test test/goldens` | PASS |
| H6.S1.M6 | Prueba intermitente ajena, corregida: el logo se lee en diferido y cambia el alto de la banda (178 o 227 px), así que la primera captura salía de dos formas. Se precarga con el ayudante que ya existía; ninguna aserción cambió | `flutter test test/identidad/nota_de_custodia_visible_test.dart` ×3 | PASS |
| H6.S1.M7 | P1 de la revisión: con un pago en duda, un 401, 403 o 409 hacía decir «El pago no se hizo» y soltaba la clave. Ahora la suelta solo una lista cerrada de códigos, en las cinco operaciones con plata | `flutter test test/unidad/clave_en_la_duda_test.dart test/billetera/pagar_con_qr_test.dart` | PASS (antes: 35 fallas) · tabla más abajo |
| H6.S1.M8 | La rama que reemplaza a #980 pasa el escaneo de secretos sin excepciones nuevas (corrida local, no el CI) | gitleaks 8.24.3 → `evidencia/escaneo-secretos.txt` | PASS |
| H6.S1.M4 | PR a `dev` | enlace en «PR» | abierto |
| H7.S1.M1 | Confirmación común `confirmarOperacion`, lista para la compra de E4 | `flutter test test/billetera/confirmar_operacion_test.dart` | PASS |
| H7.S1.M2 | El pago por QR manda `PAGO_QR`; el retiro sigue en `RETIRO` | `flutter test test/billetera/pagar_con_qr_test.dart` | PASS |
| H7.S1.M3 | Transferir pide siempre el código, con la cuenta que recibe a la vista | `flutter test test/widget/pantalla_transferir_test.dart` | PASS |
| H7.S1.M4 | Una operación en duda sobrevive al cierre de la app: al volver se comprueba antes de dejar mover plata | `flutter test test/billetera/operacion_en_duda_test.dart` | PASS |
| H7.S1.M6 | Regresión, goldens y capturas de la parte 2 | `evidencia/gates-parte2.txt` | PASS |
| H7.S1.M7 | Cargar, pagar por QR, retirar y transferir contra el servidor real de E1 | recorrido en Chromium | PASS sin parches · `evidencia/stack-real.txt` |
| H7.S1.M8 | Matar la app en el instante del pago ya no pierde la marca si pasaron más de 5 s desde que se pidió el código | `flutter test test/billetera/operacion_en_duda_test.dart` y corte real | PASS · `evidencia/stack-real.txt` |
| H7.S1.M9 | Portada e ingreso no saltan cuando carga el logo | `flutter test test/widget/logo_aporteo_reserva_alto_test.dart` | PASS; sin el arreglo, 3 fallas |
| H7.S2.M1 | Antes de pagar o transferir se avisa si ya salió el mismo importe hace minutos; si no se pudo mirar, se dice | `flutter test test/billetera/pago_igual_reciente_test.dart` | PASS |
| H7.S2.M2 | Cargar, Pagar, Retirar y Transferir iguales en Inicio; si un rótulo no entra, se apilan | `flutter test test/billetera/acciones_de_inicio_test.dart` | PASS |
| H7.S2.M3 | El código se anuncia como seis campos habilitados con nombre | `flutter test test/widget/campo_otp_semantica_test.dart` | PASS; sin el arreglo, 3 fallas |
| H7.S2.M4 | Matar la app durante un retiro: se ve en «Tus últimos retiros» y repetirlo avisa | `flutter test test/billetera/retiro_igual_reciente_test.dart` y corte real | PASS |
| H7.S2.M5 | Recorrido y cortes a los 3 s contra el servidor real, sin parches | recorrido en Chromium | PASS · `evidencia/stack-real.txt` |
| H7.S2.M6 | Soltar un botón que ya se desmontó no rompe | `flutter test test/widget/hundido_al_tocar_desmontado_test.dart` | PASS; sin el arreglo, 2 fallas |
| H7.S2.M7 | Al volver a entrar, la app busca la operación en los movimientos y nunca la repite; si se cerró escribiendo el código, dice que quedó sin confirmar. Antes la repetía sin evidencia: con `TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR=false`, el valor de TEST, ejecutaba lo que nadie confirmó | `flutter test test/billetera/operacion_en_duda_test.dart` | PASS; con el código anterior, 7 fallas |
| H7.S2.M8 | Con el segundo factor recién cambiado se dice desde cuándo se puede confirmar, en hora de La Paz | `flutter test test/billetera/confirmar_operacion_test.dart` | PASS, contra un doble del contrato de #1006 |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Job de secretos del CI en verde | Pendiente de autorización | El escaneo local con la misma versión y configuración pasa en las ramas de reemplazo (`evidencia/escaneo-secretos.txt`); #980 sigue en rojo por un commit viejo. El usuario tiene que autorizar subir las ramas |
| H7.S1.M5 — destinos de los avisos push | DESCARTADO | Cedido a E8, que lo lleva en su PR |

Fuera del plan, y de otros:

| Qué | Lo destraba |
|---|---|
| Probar retiro, seguimiento y QR de negocio contra el servidor real | Que se fusione E1 y se despliegue; la app usa su contrato 3.0.0 (commit 8aa6fe8e) |
| Que «Simular» se vea en la web de TEST | Quien mantiene el guion del host agrega `--build-arg PAGOS_DE_PRUEBA=true` (`despliegue/TEST.md`) |
| El tutorial todavía dice «Tres cosas para hacer» y «Recargar» | E5, dueña de `pantallas/soporte`; avisada |

## PR
https://github.com/PabloArauzCaballero/PasanakuBackend/pull/980, a `dev`.

## Evidencia
```text
$ dart format --output=none --set-exit-if-changed lib test        → rc 0
$ dart analyze --fatal-infos lib test                             → No issues found!
$ python3 scripts/verificar_frontend.py movil                     → TODO OK
$ flutter test test/{unidad,widget,contrato,identidad,pasanaku,billetera,navegacion,alianzas,a11y,
    dominio,conversaciones,notificaciones,rendimiento} --dart-define=PAGOS_DE_PRUEBA=true
2062 ok 0 fallas
$ flutter test test/goldens --dart-define=PAGOS_DE_PRUEBA=true     (Linux, sin --update-goldens)
492 ok 0 fallas
$ flutter test test/capturas/e2_dinero_capturas_test.dart --update-goldens
126 ok 0 fallas   (sin desbordes)
$ bash apps/movil/docker/probar-nginx.sh                          → TODO PASS (17 comprobaciones)
$ bash scripts/ci/sin_capturas.sh                                 → OK, ninguna captura nueva
```
- Latencia, red simulada de 150 ms por llamada y 6 grupos: `/grupos/participaciones` 2 → 1; movimientos pedidos a los 310 → 160 ms; el saldo sigue a los 300 ms.
- Capturas: galería privada del usuario, sin versionar: https://claude.ai/artifact/YQnQcntbQ4sdsyAmgxayL2 (la comparte su dueño). Crítica: `evidencia/critica-visual.md`. Se regeneran con `apps/movil/test/capturas/e2_dinero_capturas_test.dart`.

### Qué responde cada servicio y qué hace la app con la clave
Relevado en los contratos y en el código (`comun-web`, `aportes`, `publicidad`, `nucleo-financiero` de E1). La lista vive en `lib/dominio/rechazos_definitivos.dart`.

| Respuesta | Quién la da | Qué significa | La clave |
|---|---|---|---|
| `409 AP-CU00-02` | `comun-web`, todos los servicios con idempotencia persistida | La misma operación sigue en proceso | Se conserva |
| `409 AP-CU00-01`, `AP-CU11-13`, `AP-CU12-06`, `AP-CU139-08` | `comun-web`, retiro, QR, compra | La clave ya identifica otra operación: hay una | Se conserva |
| `409 AP-BD-*` | `comun-web` | Choque en la base; un duplicado puede ser el primer intento | Se conserva |
| `401 AP-SES-01`, `403 AP-SEG-01`, `429 AP-LIM-01` | todos | No hablan de la operación | Se conserva |
| `AP-CU21-07/08/09/12` | `aportes` | «No pude verificarlo»; `21-07` se evalúa **antes** de mirar si ya se pagó | Se conserva |
| `AP-CU11-15/18`, `AP-CU12-12/14` | `nucleo-financiero` | «No pude verificarlo»; nada se movió en ese intento | Se conserva |
| `503 AP-CU139-09`, 5xx, corte | `publicidad`, todos | Sin resultado | Se conserva |
| `AP-VAL-01..04` | `comun-web` | No pasó la validación: no se ejecutó | Se suelta |
| `AP-CU10-01..08` | recarga | Rechazo de negocio | Se suelta |
| `AP-CU11-01..07, 10..12`, `AP-CU24-02` | retiro | Rechazo de negocio; el retiro mira antes si ya existe | Se suelta |
| `AP-CU12-01..05, 07..11, 13, 15, 16` | transferencia y QR | Rechazo de negocio; el QR mira antes si ya se pagó | Se suelta |
| `AP-CU21-01..06, 10, 11` | cuota | Rechazo de negocio | Se suelta |
| `AP-CU139-01..05, 10` | compra | Rechazo de negocio | Se suelta |
| Cualquier otro código, o sin código | — | La app no lo conoce | Se conserva |

### Dinero (regla 91.6)
1. **Asientos:** los genera el servidor. En el recorrido real: 31 asientos, debe 17.110,00 = haber 17.110,00, ninguno descuadrado (`evidencia/stack-real.txt`).
2. **Idempotencia:** ante un corte, «Comprobar el pago» repite la **misma** clave, y solo un rechazo de una lista cerrada la libera (`pagar_con_qr_test.dart`, `clave_en_la_duda_test.dart`). Que el servidor no duplique es de E1.
3. **Cuadre:** la app no suma saldos. Después de cargar, pagar o retirar lo vuelve a leer del servidor. «Después de pagar te queda» es una resta en centavos enteros, solo informativa.
4. **Reversa:** un retiro rechazado muestra el monto entero que volvió, sin costo (`seguimiento_de_retiro_test.dart`).
5. **Redondeo:** ninguno; los importes viajan como la cadena decimal del servidor.

### Seguridad (regla 90.6)
| Amenaza | Control | Prueba | Riesgo residual |
|---|---|---|---|
| Pagar a otro, o un importe distinto del que se ve | Negocio e importe antes de autorizar y junto al botón; leer nunca paga (`confirmar_pago.dart`) | `pagar_con_qr_test.dart` | Un QR pegado encima por un tercero: lo delata solo el nombre que manda el servidor |
| Que otro pague con el teléfono abierto | Segundo factor en cada pago, ligado a esa operación (`cu12_segundo_factor_de_pago.dart`) | casos «código incorrecto» y «no acepta la evidencia» | La validez de la evidencia la decide el servidor |
| Cobrar dos veces por reintento | Misma clave ante corte; doble toque bloqueado (`cu12_pagar_qr.dart`) | casos «se corta al pagar» y «paga una vez» | En la web, matar el navegador en los primeros 5 s: ver Riesgos |
| Simular dinero en producción | Constante de compilación apagada por omisión | dos builds comparadas | Si se enciende por error en producción, debe rechazarlo el servidor |
| Operar sin identidad | `acceso_a_rutas.dart:36` | `acceso_a_rutas_test.dart` | Es comodidad: la barrera es el servidor |
| Filtrar el QR en la URL | Viaja en el cuerpo y queda en memoria (`cu12_cobro_por_qr.dart`) | `pagar_con_qr_test.dart` | ninguno conocido |

## No cubierto
- TEST, teléfono físico y cámara. La lectura del QR se probó desde el texto ya leído. El servidor real se probó solo en la web, en Chromium.
- Matar la app en medio de un pago en Android o iOS: se probó solo en Chromium.
- `Dockerfile.movil-web` completo no se construyó. Se probó su etapa final (nginx y web ya compilada) sirviendo la app.
- Las pruebas de `integration_test/` (dispositivo) no se corrieron.
- La latencia es de red simulada; no predice los tiempos de TEST.

## Desvíos del plan
- El doble de la cuenta de retiro iba a activarse por `--dart-define`; vive solo en las pruebas, así ninguna build puede llevarlo.
- Dos archivos de prueba previstos en `test/dominio` se resolvieron en las suites de pantalla; el plan quedó corregido.
- El plan creía que los goldens se comparaban en macOS. Es Linux: se agregó H6.S1.M5.
- E1 cambió su contrato a mitad de camino (2.2.0 → 3.0.0): se agregó H2.S1.M5.
- Alcance sumado al planificar: la app pedía el retiro sin cotización previa y el servidor lo rechaza con `AP-CU11-10`. Sin arreglarlo, retirar con costo no andaba.

## Riesgos residuales
- La operación en duda se guarda en el almacén seguro (cifrado) con el importe y el destino, sin código ni evidencia: hacen falta para repetir exactamente el mismo pedido. Si el almacén falla, la app no frena el pago y se pierde solo esa protección.
- Al volver se reconoce la operación por importe, moneda y hora: el movimiento no trae la clave. Si la misma persona hizo otra igual desde otro aparato en ese lapso, la app dirá que «sí se hizo» y no repetirá nada.
- El recorrido contra el servidor real de `evidencia/stack-real.txt` es anterior a H7.S2.M7: la comprobación nueva se probó solo contra un doble.
- **Solo en la web:** si el navegador entero muere antes de unos 5 s desde que se pidió el código, la app pierde su marca local. Al volver no lo cuenta sola, pero avisa antes de repetir un pago, una transferencia o un retiro del mismo importe hecho en los últimos 10 minutos. Pasado ese plazo ya no avisa.
- Si la app muere justo al mandar y el pago **no** se hizo, al volver puede no decir nada y mostrar «Pagar»: no se cobró, así que pagar es correcto.
- El aviso compara importe y hora, no a quién: los movimientos no lo dicen. Puede preguntar de más. El dato se pidió a E1.
- El menú lateral de escritorio no tiene Transferir; sí las acciones de Inicio.
- Las hojas de confirmación muestran dos agarraderas (sistema de diseño, ya estaba).
- El nginx de la web no comprime: `main.dart.js` viaja entero. Fuera de lo pedido; conviene sumarlo.
- Los retiros propios, `evidenciaMfa`, `pagadoEn` y `destinoDeConfirmacion` se leen o mandan a mano porque el cliente generado de esta rama no los trae; al fusionar E1 conviene pasar al generado.

## Decisiones y ambigüedades
| # | Supuesto tomado | Confirmar con |
|---|---|---|
| A1 | La cuenta de retiro es la misma que la de cobro (sin confirmar en el pedido) | el usuario |
| A2 | Resuelta: pagar por QR pide siempre segundo factor (decisión del usuario, registrada en el contrato de E1) | — |
| A3 | Cargar, Pagar, Retirar y Transferir son iguales en Inicio; «Aportar» queda en su tarjeta (pedido de la orquestadora) | el usuario |
| A5 | La ventana del aviso de pago igual es de 10 minutos | el usuario |
| A4 | En pantalla se dice «Cargar» en vez de «Recargar» | el usuario |
