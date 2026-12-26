# Reporte — E3 · Una compra cuyo pago se reversó se ve como revertida

> **AVANCE: 53 / 53 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e3-marketplace-servidor-20261225`, sobre `dev` 09133123a (que ya tiene #977)
- Peldaño de evidencia alcanzado: `TESTED`; el corte de tarifas y de núcleo, `VERIFIED` con servicios
  reales. El evento del reverso sale del pacto: falta verlo con un reverso de núcleo real.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `pago_revertido_en` en el modelo; el esquema se aplica dos veces | `psql -f sql/aplicar.sql` ×2, `verificar_boveda.py` | PASS, salida 0 |
| H1.S1.M2 | El reverso marca la compra una vez, llegue antes o después de conocerse el pago; el stock no vuelve | `integrationTest --tests '*CU139PagoRevertido*'` | PASS, con el rol real de la base |
| H1.S1.M3 | Ventas y «Mis compras» devuelven `pagoRevertidoEn` (contrato 4.1.0, solo agrega) | `webTest` | PASS |
| H1.S1.M4 | Pacto `nucleo-financiero-publicidad-transaccion-reversada`, lado consumidor | la misma prueba, que lee el archivo | PASS |
| H1.S1.M5 | El portal dice «Pago revertido», con texto e ícono | `yarn test`, `playwright test` | PASS; capturas miradas en 3 anchos y 2 temas |
| H2.S1.M1 | Una compra cuyo saldo llegó tarde y se devolvió no vuelve a «apartada» | la prueba nueva: en rojo antes del cambio, en verde después | PASS |
| H2.S1.M2 | La prueba del almacén mide el error y los pedidos, no los segundos | `test --tests '*AlmacenDelSocio*'` | PASS |
| H2.S1.M3 | El portal explica qué hacer si el acceso no tiene rol (`AP-CU145-16`) | `yarn test`, `yarn typecheck`, `yarn lint` | PASS |
| H2.S1.M4 | Los usuarios de prueba usan un código sin repetir | `integrationTest` de publicidad | PASS |
| H2.S1.M5 | Con el almacén caído, leer una foto es 404 `AP-CU147-08` sin caché y guardarla 503 `AP-CU147-09` | `webTest`, `integrationTest` | PASS |
| H2.S1.M6 | El portal le dice a quien no tiene acceso a un negocio a quién pedirlo | `yarn test`, `playwright test` | PASS; capturas miradas en 3 anchos y 2 temas |
| H3.S1.M1 | Al cambiar la cuenta bancaria de un negocio sale un aviso para cada persona que maneja su caja | `integrationTest --tests '*CU149AvisoDeCuenta*'` | PASS |
| H3.S1.M2 | Pactos con núcleo (consumidor) y con notificaciones (productor) | la misma prueba, que lee los dos archivos | PASS |
| H4.S1.M1 | Si tarifas muere cotizando, el reintento la retoma a los 30 segundos y no al día siguiente | `:servicios:tarifas:integrationTest --tests '*CU30CompraAAliado*'` | PASS; sin la configuración, falla |
| H4.S1.M2 | Dos u ocho cotizaciones iguales a la vez dan una sola | `--tests '*CU30CotizacionAjena*'` | PASS; antes, violación de unicidad |
| H4.S1.M3 | Con otro servicio caído, la entrega se reintenta cada 30 segundos y se paga una vez al volver | `--tests '*CU139PagoAlVolver*'` | PASS |
| H4.S1.M4 | Una entrega sin pagar cuenta como trabada a los 10 minutos | el mismo | PASS |
| H4.S2.M1 | Queda el código con que falló el último intento | `test --tests '*BilleteraPorHttp*'`, comparación de esquemas | PASS |
| H4.S2.M2 | Lista de compras trabadas, la misma cuenta que la alarma | `--tests '*CU139ComprasTrabadas*'` | PASS |
| H4.S2.M3 | Solo Tesorería y Soporte la ven | `webTest --tests '*ComprasTrabadas*'` | PASS |
| H4.S1.M5 | Tarifas o núcleo mueren durante una entrega: se paga sola al volver, una vez | `recorridos_t2.py <TMP> mte` ×3 y `r8` | PASS: a los 10, 0 y 0 segundos; `evidencia/corte-de-servicios-reales.txt` |
| H4.S1.M6 | Un 4xx sin código de caso de uso (gateway, permisos, validación) no cierra la compra ni el pago: se reintenta | `test --tests '*BilleteraPorHttp*'` | PASS; antes, rechazo definitivo con el saldo que podía estar apartado. La prueba anterior pedía lo contrario para un cuerpo ilegible: se cambió el requisito, no se aflojó |
| H5.S1.M1 | Tras retirar se ve el saldo nuevo y el comprobante | `yarn test` | PASS |
| H5.S1.M2 | Se explica la espera de una cuenta recién cambiada | `yarn test` | PASS |
| H5.S1.M3 | Usuarios no desborda en tablet | `yarn playwright test` | PASS; capturas miradas |
| H5.S1.M4 | El chat dice qué falló | pruebas de `packages/chat-socios` | PASS, 85 y 20 |
| H5.S1.M5 | La invitación cabe en el teléfono | captura | mirada en móvil, tablet y tema oscuro |
| H5.S1.M6 | La prueba de la planilla bomba ya no falla con la máquina cargada | `:servicios:publicidad:test --rerun` | PASS: 0,6 segundos; antes, 2, y venció el tope de 5 una vez con otras suites en paralelo |
| H5.S1.M7 | Un retiro autorizado se ve «Procesando», sin prometer un plazo | `yarn workspace @aportaya/portal-socios test` y `test:e2e` | PASS |
| H6.S1.M1 | Solo una lista cerrada de códigos de núcleo es un rechazo; el resto se reintenta | `test --tests '*BilleteraPorHttp*'` | PASS |
| H6.S1.M2 | Una compra que no sabe si apartó su saldo le pregunta a núcleo a los 2 minutos y se cierra sola | `integrationTest --tests '*EnConfirmacion*'` | PASS, 8 casos; con un doble declarado de núcleo |
| H6.S1.M3 | Un reintento de la persona reinicia esa espera | el mismo | PASS; sin el cambio, en rojo |
| H6.S1.M4 | Si núcleo rechaza la marca de la entrega, no se paga | el mismo | PASS |
| H6.S1.M5 | Métrica `aportaya.publicidad.billetera.credencial_rechazada` | `test --tests '*BilleteraPorHttp*'` | PASS |
| H6.S1.M6 | Pacto `publicidad-nucleo-financiero-retencion-de-compra`, lado consumidor | `contractTest` | PASS, 23 interacciones con el pacto anterior |
| H7.S1.M1 | `publicidad.compra_actualizada`: un evento por cada cambio, en la misma transacción | `integrationTest --tests '*AvisosDeCompra*'` | PASS, 7 casos |
| H7.S1.M2 | «En confirmación» a los 20 intentos (entre 12 y 17 minutos), una vez, también si la consulta falla de un modo no previsto; después, confirmada o no realizada | la misma | PASS |
| H7.S1.M3 | Solo recibe quien atiende las ventas de esa sucursal, de a 20 personas por evento | la misma | PASS |
| H7.S1.M4 | Con el reverso antes que el pago no sale «cobraste»; el reverso repetido no avisa de nuevo | `integrationTest --tests '*PagoRevertido*'` | PASS; las dos en rojo antes del arreglo |
| H7.S1.M5 | Pacto `publicidad-notificaciones-compra-actualizada` y esquema del evento | la prueba lee el pacto | PASS |
| H6.S1.M7 | Una compra cerrada se vuelve a mirar a la hora y al día; el saldo que aparezca se devuelve con reintento y, si no sale en 10 minutos, cuenta como trabada (P2 de R1) | `integrationTest --tests '*SaldoDeCompraCerrada*' --tests '*ComprasTrabadas*'` | PASS; las cinco pruebas en rojo antes del arreglo |
| H7.S1.M6 | El catálogo rechaza una ubicación con más de dos decimales, sin repetirla (condición 191) | `webTest --tests '*CatalogoDeAliadosWebTest*'` | PASS |
| H6.S2.M1 | Con núcleo real y sin que nadie reintente: la compra sigue o se cierra sola a los 2 minutos, y el saldo apartado tarde se devuelve | cortes con los servicios reales | PASS, `evidencia/corte-con-nucleo-real.txt` |
| H7.S1.M7 | Ventas en teléfono: texto y etiqueta alineados (P3 de R2) | `playwright test` y capturas | PASS, 62; capturas miradas |
| H8.S1.M1 | El portal suelta la clave solo con una lista cerrada de rechazos (P1 de R7 y E1) | `yarn workspace @aportaya/portal-socios test` | PASS, 169 |
| H8.S1.M2 | Un retiro sin respuesta, después «en proceso» y después hecho usa siempre la misma clave; también al salir y volver | `retiro-en-duda.spec.ts` y `playwright test` | PASS, 4 casos y 63 recorridos; capturas miradas en 3 anchos y 2 temas |
| H8.S1.M3 | Cada venta, usuario y producto tiene su propia clave | `nucleo.spec.ts` | PASS |
| H8.S1.M4 | `AP-CU00-03` y `04` de núcleo son duda para publicidad | `test --tests '*BilleteraPorHttp*'` | PASS |
| H8.S1.M5 | Recargar o volver a ingresar no pierde el retiro en duda (P2 de R2) | `retiro-en-duda.spec.ts` y `playwright test` | PASS, 173 y 63 |
| H8.S1.M6 | Con una duda, `AP-CU149-01`, `02`, `03` y `06` no sueltan la clave (P3 de R7) | la misma | PASS |
| H9.S1.M1 | Un archivo que falta se distingue de un almacén caído y se cuenta en `aportaya.publicidad.archivos.faltantes` | `test --tests '*AlmacenDelSocio*'` | PASS |
| H9.S1.M2 | Fotos y documentos del expediente que faltan: 404 | `webTest` e `integrationTest` | PASS |
| H9.S1.M3 | Un pedido que no acepta el formato del archivo recibe 406 `AP-VAL-04` | `webTest`, y servicios reales detrás del gateway | PASS, 208; fallaba antes del arreglo |

## A medias
ninguna

## Pendiente
ninguna dentro de este plan

## Evidencia
```text
sobre la unión con dev 09133123a (25/12/2026, 13:50 hora de Bolivia), fallos 0 en todo:
publicidad: integrationTest 404 · webTest 206 · test 131 · contractTest 23 · testBarrido 2
tarifas: integrationTest 227 · webTest 114 · test 83 · testBarrido 2
cumplimiento 431 · 142 · 49 · 2 y notificaciones 291 · 63 · 183 · 2
contratos de todos los servicios, comun-web y barrido general: en verde · identidad: no se repitió, la rama no la toca
esquema: aplicar.sql dos veces, salida 0 y 0 · SIN DERIVA desde dev (77481 objetos) · prueba de humo: salida 0
portal: typecheck y lint salida 0 · 162 passed (Vitest) · 62 passed (Playwright)

después de H6.S1.M7: publicidad integrationTest 410 · webTest 207 · test 131 · contractTest 23 · testBarrido 2, fallos 0 · SIN DERIVA (77482 objetos)

sobre la unión con la corrida 4 (e49283b03): publicidad integrationTest 446 · webTest 208 · test 137 · contractTest 23 · testBarrido 2; tarifas, contratos de núcleo y barrido general en verde; SIN DERIVA (78618 objetos); portal 173 y 63
servicios reales: retiro del negocio con la misma clave y otro código → el mismo retiro, una sola fila; 12 pedidos de una foto sin archivo → 404 y el servicio sigue

antes, sobre la unión con #977 (9f85a84bc):
publicidad: integrationTest 388 · webTest 206 · test 130 · contractTest 17 · testBarrido 2, fallos 0 
publicidad, después de H6: integrationTest 396 · webTest 206 · test 131 · contractTest 23 · testBarrido 2, fallos 0
publicidad, después de H7: integrationTest 403 · webTest 206 · test 131 · contractTest 23 · testBarrido 2, fallos 0
tarifas: integrationTest 227 · webTest 114 · test 83 · testBarrido 2, fallos 0
cumplimiento 428 · 138 · 49 · 2, identidad 534 · 243 · 272 · 3 y notificaciones 266 · 63 · 167 · 2, fallos 0
contratos de todos los servicios, comun-web y barrido general: en verde · verificar_rol_real: salida 0
esquema: SIN DERIVA desde dev (b5a47bbe8) y test (77315 objetos) · semillas dos veces: filas 1504 -> 1504
portal, sobre la unión con #977 (9f85a84bc): 162 passed (Vitest) · 62 passed (Playwright)
aplicar.sql dos veces: salida 0 y 0 · verificar_boveda, criterios, seguridad, matriz_negativa, narrativas: salida 0
```
- Artifact de capturas: `portal-socios-capturas`, del CI, cuando haya PR.

### Dinero (regla 91.6)
Este cambio no mueve dinero: el contra-asiento lo hace núcleo (CU-14). Idempotencia: el mismo evento dos veces no se procesa de nuevo, y otro
evento del mismo reverso conserva la primera fecha.

## No cubierto
- Un reverso de núcleo real pasando por Kafka, y el lado productor del pacto (E1).
- H2.S1.M1 contra núcleo real: se probó con el doble. Toca la parte que aprobó R1: necesita su nueva revisión.
- El gateway real con el almacén caído: se probó la respuesta del servicio, no Kong. Las compras siguen contestando 503 con núcleo caído: lo cubre el cambio de Kong (E10).
- El aviso de la cuenta con núcleo, Kafka y notificaciones reales: el lado de E1 está en su PR y el de E12 en su rama.
- La pantalla del backoffice que muestra las compras trabadas: la hace E6.
- La pantalla de la app (E4).
- Los avisos de compra pasando por Kafka y notificaciones reales: E12 ya lee siete de los diez hechos; le faltan `EN_CONFIRMACION`, `CONFIRMADA` y `NO_REALIZADA`, que hoy ignora sin fallar.

## Desvíos del plan
- Los avisos estaban fuera de alcance; entraron como H7 a pedido de la orquestadora.

## Riesgos residuales y deuda
- Si un pedido viejo aparta el saldo más de un día después de cerrada la compra, publicidad no vuelve a mirar. El saldo vuelve con el vencimiento automático de núcleo, que **no existía** al escribir esto: lo agrega E1 (condición 250). Comprobado con servicios reales en [pasada-8-9-y-vencimiento.txt](./evidencia/pasada-8-9-y-vencimiento.txt).
- El portal todavía no tiene una pantalla de soporte a la que enlazar: se explica qué pasó, sin enlace.
- `transaccion_reversada` con origen `COMPRA_A_ALIADO` y una retención desconocida va a la cola muerta: alguien tiene que mirarla.
- El esquema de los eventos no se regeneró entero: el extractor cambia otros 35 archivos, de otros servicios. Se agregó solo el de este evento.
- Si la persona cierra la pestaña o usa otro equipo con un retiro del negocio en duda, el portal no lo sabe. Lo frena el servidor con `AP-CU11-25` («retiro igual»), que escribe E1: **los retiros de negocios no se encienden sin eso**.
- Con el almacén caído las fotos también contestan 404 sin caché, no 503: el gateway saca de servicio a quien repite 503. Se revisa cuando el gateway deje de contarlos.
- Cambió a propósito una prueba: antes un 422 sin código soltaba la clave; ahora la conserva, porque un rechazo sin nombre es una duda.

## Decisiones y ambigüedades
| Pregunta para el usuario | Supuesto tomado |
|---|---|
| Si se reversa el pago de algo ya entregado, ¿quién asume la pérdida y puede reclamar el negocio? | Solo se muestra: hoy la pérdida queda del lado del negocio |
