# Plan — E3 · Una compra cuyo pago se reversó se ve como revertida

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-25-e3-marketplace-servidor` (#977)
- Resultado observable: cuando Operaciones reversa el pago de una compra ya entregada, el negocio la ve «Pago revertido» en Ventas y quien compró, en «Mis compras», en vez de seguir figurando como cobrada.
- Kill-test: reversar el pago de una compra `PAGADA` y mirar Ventas: si sigue diciendo «Liberada», esto no está hecho.

## Alcance
- IN: consumir `nucleo_financiero.transaccion_reversada`, guardar la fecha, mostrarla en los dos contratos y en el portal, y el pacto.
- OUT: el texto y el envío de los avisos (E12), la pantalla de la app (E4), devolver stock, y quién asume la pérdida.
- Ambigüedades registradas: ¿quién asume la pérdida si el negocio ya entregó, y puede reclamar? A confirmar con el usuario. Supuesto: solo se muestra.

## Hallazgos
- El evento ya existe. Para el pago a un aliado lleva `origenTipo = COMPRA_A_ALIADO` y `origenId` = la retención (`CU13PagarAlAliado`, `EventosDelReverso`).
- Una compra pasa a `PAGADA` después de la entrega, y puede enterarse del pago más tarde que del reverso. Por eso se busca por la retención y no se exige `PAGADA`: el orden de llegada no importa.
- El estado no cambia: un valor nuevo en el enumerado rompería a una app vieja. Se agrega `pagoRevertidoEn`.

## H1 — La compra se ve como lo que es
**CA:** Dada una compra pagada, cuando su pago se reversa, entonces el negocio y quien compró la ven revertida. **DoD:** los comandos de la tabla. **Estado:** HECHO

### H1.S1 — Servidor y portal
**CA:** ver H1. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Columna `pago_revertido_en` en el modelo | se aplica dos veces y la bóveda es coherente | `psql -f sql/aplicar.sql` ×2 y `verificar_boveda.py` → salida 0 | HECHO |
| H1.S1.M2 | El consumidor la marca una vez, en cualquier orden | repetido o antes de `PAGADA`, una sola marca; el stock no vuelve | `integrationTest --tests '*CU139PagoRevertido*'` → verde | HECHO |
| H1.S1.M3 | Ventas y «Mis compras» la devuelven | `pagoRevertidoEn` en los dos contratos | `webTest --tests '*Ventas*' --tests '*MisCompras*'` → verde | HECHO |
| H1.S1.M4 | Pacto con núcleo | la prueba del consumidor sale del archivo | `integrationTest --tests '*CU139PagoRevertido*'` → verde | HECHO |
| H1.S1.M5 | El portal dice «Pago revertido» | en 3 anchos y 2 temas, sin depender del color | `yarn test:e2e` y capturas miradas | HECHO |

## H2 — Pendientes de la revisión de #977
**CA:** Dada una compra rechazada por falta de confirmación cuyo saldo se apartó tarde y ya se devolvió, cuando la persona confirma con la misma clave, entonces no queda «apartada» con una retención cerrada. **DoD:** los comandos de la tabla. **Estado:** HECHO

### H2.S1 — Compra y prueba del almacén
**CA:** ver H2. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | La compra cuyo saldo ya se devolvió no se reabre (P3 de R1) | recibe `AP-CU13-13`, que en la app empieza una compra nueva | `integrationTest --tests '*CU139ConfirmacionDeCompra*'` → verde | HECHO |
| H2.S1.M2 | La prueba del almacén no depende del reloj (T1) | corta por `SocketTimeoutException`; con el circuito abierto no sale ningún pedido | `test --tests '*AlmacenDelSocio*'` → verde | HECHO |
| H2.S1.M3 | El portal explica `AP-CU145-16` (P3 de R4) | dice que falta el rol y qué hacer | `yarn test` y `yarn typecheck` → verde | HECHO |
| H2.S1.M4 | Los usuarios de prueba no chocan entre sí (P3 de R4) | el código sale de una secuencia, no de 8 caracteres de un UUID | `integrationTest` de publicidad → verde | HECHO |
| H2.S1.M5 | Una foto que el almacén no entrega no saca a publicidad del gateway | leerla es 404 `AP-CU147-08` sin caché; guardarla, 503 `AP-CU147-09` sin cambios | `webTest --tests '*GuardadosEImagenes*'` e `integrationTest --tests '*CU147FotosDelProducto*'` → verde | HECHO |
| H2.S1.M6 | Quien entra sin acceso a un negocio sabe qué hacer (pedido de E7) | dice a quién pedirlo y no revela si hay un vínculo sin rol | `yarn test`, `playwright test` y capturas miradas | HECHO |

R1 proponía cambiar la clave derivada al reabrir. Se eligió no reabrir: sin columna ni clave nuevas, y sin riesgo de apartar dos veces el saldo.

## H3 — Al negocio se le avisa cuando cambia la cuenta que recibe su plata
**CA:** Dado un negocio con varias personas, cuando se registra o cambia su cuenta bancaria, entonces cada persona que maneja la caja recibe un aviso, también quien hizo el cambio. **DoD:** los comandos de la tabla. **Estado:** HECHO

### H3.S1 — De núcleo a notificaciones
**CA:** ver H3. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Escuchar `cuenta_de_negocio_registrada` y publicar `cuenta_de_negocio_cambiada` | sale una vez por aviso de núcleo, sin número ni titular, para quien ve la billetera de todo el negocio; con más de 20 personas salen varios | `integrationTest --tests '*CU149AvisoDeCuenta*'` → verde | HECHO |
| H3.S1.M2 | Los dos pactos | la prueba lee los dos archivos | mismo comando → verde | HECHO |

## H4 — Si tarifas o núcleo se caen durante una entrega, el negocio cobra apenas vuelven (condición 97)
**CA:** Dada una entrega confirmada con tarifas caída, cuando tarifas vuelve, entonces se paga sola en 2 minutos como mucho y una sola vez; si pasan 10 minutos sin pagarse, suena la alarma. **DoD:** los comandos de la tabla y el corte con servicios reales de T2. **Estado:** HECHO

Causa: tarifas reservaba la clave por 24 horas; si moría cotizando, cada reintento recibía 409 «en proceso» ese día entero. Además, publicidad espaciaba sus reintentos hasta 30 minutos.

### H4.S1 — Tarifas y publicidad
**CA:** ver H4. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Cotizar es retomable: la reserva dura 30 segundos | en proceso dentro del plazo; después se retoma sin cotizar dos veces | `:servicios:tarifas:integrationTest --tests '*CU30CompraAAliado*'` → verde | HECHO |
| H4.S1.M2 | Cotizaciones iguales a la vez dan una sola; con otro importe, AP-CU30-07 | con dos y con ocho, sin el filtro HTTP | `--tests '*CU30CotizacionAjena*'` → verde | HECHO |
| H4.S1.M3 | Con otro servicio caído, publicidad reintenta siempre a los 30 segundos | se paga al volver, una sola vez | `:servicios:publicidad:integrationTest --tests '*CU139PagoAlVolver*'` → verde | HECHO |
| H4.S1.M4 | La métrica de compras trabadas cuenta lo que lleva 10 minutos sin pagarse o sin devolverse | a los 9 minutos no cuenta, a los 11 sí | mismo comando → verde | HECHO |
| H4.S1.M5 | El corte con los servicios reales | matar tarifas en una entrega y medir desde que vuelve: 2 minutos como mucho, un solo pago | `recorridos_t2.py <TMP> mte` ×3 y `r8` → `PAGADA`, un pago | HECHO |
| H4.S1.M6 | Un 4xx sin código de caso de uso no cierra la compra ni el pago (condición 181, E1) | gateway, permisos o validación: se reintenta; solo un `AP-CU…` es un rechazo | `:servicios:publicidad:test --tests '*BilleteraPorHttp*'` → verde | HECHO |

### H4.S2 — Operaciones ve cuáles son (para producción, no para TEST)
**CA:** Dada la alarma de compras trabadas, cuando Tesorería o Soporte la abre, entonces ve qué negocio espera, desde cuándo, en qué paso y con qué código falló, sin datos de quien compró. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S2.M1 | Guardar con qué código falló el último intento | el de núcleo o el estado HTTP; nunca un mensaje | `test --tests '*BilleteraPorHttp*'` → verde; esquema sin deriva desde `dev` y `test` | HECHO |
| H4.S2.M2 | `GET /publicidad/compras/trabadas` | la lista y la alarma cuentan lo mismo; paginada y en orden estable | `integrationTest --tests '*CU139ComprasTrabadas*'` → verde | HECHO |
| H4.S2.M3 | Solo con `BILLETERA_VER_TERCEROS`, que ya tienen Tesorería y Soporte | sin sesión 401; quien compra, el negocio o publicidad, 403 | `webTest --tests '*ComprasTrabadas*'` → verde | HECHO |

## H5 — Lo que las personas ven en el portal
**CA:** Dado un negocio que usa el portal, cuando retira, cambia su cuenta, administra usuarios, chatea o acepta una invitación, entonces ve lo que de verdad pasó y nada se corta en su pantalla. **DoD:** los comandos de la tabla y capturas miradas. **Estado:** HECHO

### H5.S1 — Defectos vistos por pantalla (E9)
**CA:** ver H5. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Tras retirar se ve el saldo nuevo | el saldo se vuelve a leer y el comprobante queda a la vista | `yarn test saldo-tras-retirar` → verde | HECHO |
| H5.S1.M2 | La espera de una cuenta recién cambiada se explica | dice hasta cuándo no se puede retirar | `yarn test` → verde | HECHO |
| H5.S1.M3 | Usuarios no desborda en tablet | las acciones caben, y «Mover a…» tiene nombre accesible | `yarn playwright test` y capturas → verde | HECHO |
| H5.S1.M4 | El chat dice qué falló | el mensaje del error, no uno genérico | pruebas de `packages/chat-socios` → verde | HECHO |
| H5.S1.M5 | La invitación cabe en el teléfono | nada sale de la tarjeta | captura «invitación» → mirada | HECHO |
| H5.S1.M6 | La prueba de la planilla bomba no depende de la carga de la máquina | mismos 260 MB y mismas comprobaciones, armados más rápido | `:servicios:publicidad:test --rerun` → verde | HECHO |
| H5.S1.M7 | Un retiro autorizado se ve «Procesando», sin prometer un plazo (E1) | el mismo texto que en proceso; «En retiro» no dice cuántos días | `yarn workspace @aportaya/portal-socios test` → verde | HECHO |

## H6 — Una falla de la billetera no es un rechazo (condición 181, TEST)
**CA:** Dada una compra cuya respuesta se perdió (corte, 401, 403, 429 o 5xx), cuando la billetera vuelve, entonces la compra se cierra sola con lo que de verdad pasó; nunca hay dos saldos apartados ni una compra rechazada con el suyo apartado. **DoD:** los comandos de la tabla. **Estado:** HECHO

### H6.S1 — Publicidad
**CA:** ver H6. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H6.S1.M1 | El rechazo definitivo es una lista cerrada de códigos | lo que no está en ella se reintenta con la misma clave | `test --tests '*BilleteraPorHttp*'` → verde | HECHO |
| H6.S1.M2 | A los 2 minutos sin saber, se le pregunta a núcleo | apartada sigue, devuelta o ninguna cierra y devuelve la unidad, sin respuesta espera | `integrationTest --tests '*EnConfirmacion*'` → verde | HECHO |
| H6.S1.M3 | Un reintento de la persona reinicia esa espera | a los 60 segundos del último pedido no se pregunta; a los 130, sí | mismo comando → verde | HECHO |
| H6.S1.M4 | Si núcleo no acepta la marca de la entrega, no se paga | ningún pedido de pago; queda PAGO_FALLIDO con su código | mismo comando → verde | HECHO |
| H6.S1.M5 | Un 401 o 403 a la credencial de publicidad suma en su métrica | un rechazo de negocio no suma | `test --tests '*BilleteraPorHttp*'` → verde | HECHO |
| H6.S1.M6 | Pacto de la consulta, lado consumidor | seis respuestas, incluido el 404 del gateway | `contractTest` → verde | HECHO |
| H6.S1.M7 | Una compra cerrada no deja saldo apartado sin que nadie lo vea (P2 de R1) | se pregunta a la hora y al día; lo que aparezca se devuelve con reintento y cuenta como trabada mientras no salga | `integrationTest --tests '*SaldoDeCompraCerrada*'` → verde | HECHO |

### H6.S2 — Con núcleo real
**CA:** ver H6. **DoD:** cortar núcleo con el saldo ya apartado, con los servicios reales. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H6.S2.M1 | El corte con la consulta real de núcleo | la compra pasa a RETENIDA sola, una retención | corte con servicios reales → `evidencia/corte-con-nucleo-real.txt` | HECHO |

## H7 — Ninguna compra queda en silencio (pedido de la orquestadora, con E12)
**CA:** Dada una compra, cuando le pasa algo que importa, entonces quien compró y quienes atienden las ventas de esa sucursal pueden recibir un aviso, una sola vez; si queda en confirmación, a quien compró se le dice que no compre de nuevo. **DoD:** los comandos de la tabla. **Estado:** HECHO

### H7.S1 — Evento `publicidad.compra_actualizada`
**CA:** ver H7. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H7.S1.M1 | Cada cambio de la compra se publica una vez, en su misma transacción | comprar, entregar, cobrar, cancelar, vencer y rechazo del pago, repetidos, dan un evento cada uno | `integrationTest --tests '*AvisosDeCompra*'` → verde | HECHO |
| H7.S1.M2 | En confirmación, y cómo terminó | un aviso a los 20 intentos (entre 12 y 17 minutos), aunque la consulta falle de un modo no previsto; después, confirmada o no realizada | mismo comando → verde | HECHO |
| H7.S1.M3 | Solo a quien atiende esa sucursal | 21 personas dan 2 eventos; otra sucursal o vínculo revocado, nada | mismo comando → verde | HECHO |
| H7.S1.M4 | Nadie recibe «cobraste» después de «se revirtió» | si el reverso llega antes que el pago, solo sale el reverso | `integrationTest --tests '*PagoRevertido*'` → verde | HECHO |
| H7.S1.M5 | Pacto y esquema del evento | la prueba compara el evento con los campos del pacto | mismo comando → verde | HECHO |
| H7.S1.M6 | Una prueba falla si el catálogo acepta una ubicación más precisa que 1 km (condición 191) | más de dos decimales da 400 y no repite la ubicación | `webTest --tests '*CatalogoDeAliadosWebTest*'` → verde | HECHO |
| H7.S1.M7 | En teléfono, el texto de «Pago revertido» va alineado con su etiqueta (P3 de R2) | se leen juntos en tres anchos y dos temas | captura «ventas» → mirada | HECHO |

## H8 — Un retiro en duda no se convierte en dos (P1 de R7 y E1)
**CA:** Dado un pedido del portal cuya respuesta no se conoce, cuando la persona repite, entonces viaja con la misma clave hasta que el servidor diga que lo hizo o que no; en un retiro, ni salir y volver ni un código mal escrito empiezan otro. **DoD:** los comandos de la tabla. **Estado:** HECHO

### H8.S1 — La clave de cada operación en el portal
**CA:** ver H8. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H8.S1.M1 | Solo una lista cerrada de rechazos suelta la clave | sin red, 5xx, `AP-CU00-01` a `04`, un código desconocido, sesión, permiso y límite la conservan | `yarn test nucleo` → verde | HECHO |
| H8.S1.M2 | El retiro en duda conserva clave, evidencia y monto | sin respuesta, 409, 503 y hecho: siempre la misma clave; también con otro código o al salir y volver | `yarn test retiro-en-duda` → verde | HECHO |
| H8.S1.M3 | La duda sobre una venta, un usuario o un producto no toca a otra | cada cosa tiene su clave | `yarn test nucleo` → verde | HECHO |
| H8.S1.M4 | Publicidad trata `AP-CU00-03` y `04` de núcleo como duda | apartar, pagar y devolver dan NO_DISPONIBLE | `test --tests '*BilleteraPorHttp*'` → verde | HECHO |
| H8.S1.M5 | Recargar o volver a ingresar no pierde el retiro en duda (P2 de R2) | queda escrito en la pestaña antes de enviarse, sin código, evidencia ni cuenta | `yarn test retiro-en-duda` → verde | HECHO |
| H8.S1.M6 | Con una duda, lo que el servidor mira antes que la clave no la suelta (P3 de R7) | interruptor, permiso y cuenta la conservan; sin duda previa, no | mismo comando → verde | HECHO |

## H9 — Un archivo que falta no se confunde con un almacén caído
**CA:** Dado un archivo que la base conoce y el almacén no tiene, cuando alguien lo pide, entonces recibe 404, queda contado y el resto del servicio sigue andando. **DoD:** los comandos de la tabla. **Estado:** HECHO

### H9.S1 — Publicidad
**CA:** ver H9. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H9.S1.M1 | El almacén distingue «no está» de «no responde», y cuenta lo que falta | no abre el circuito; la métrica nace en 0 | `test --tests '*AlmacenDelSocio*'` → verde | HECHO |
| H9.S1.M2 | Las fotos y los documentos del expediente que faltan dan 404 | ninguno da 503 | `webTest --tests '*GuardadosEImagenes*'` e `integrationTest --tests '*CU143Documentos*'` → verde | HECHO |
| H9.S1.M3 | Un pedido que no acepta el formato del archivo recibe el error del contrato | 406 `AP-VAL-04`, con cuerpo JSON | `webTest --tests '*GuardadosEImagenes*'` → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Se apoya en #977 sin fusionar | rehacer si cambia | rama aparte, sobre su punta |
