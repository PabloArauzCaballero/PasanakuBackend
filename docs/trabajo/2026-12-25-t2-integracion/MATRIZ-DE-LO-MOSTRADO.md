# Matriz de lo mostrado · versión 13 (2027-01-01) sobre la 12, la 11, la 10, la 9 y la 8 (2026-12-26, 04:25 UTC)

> **Cerradas en los tres escenarios, tocando la pantalla contra servicios: ventas, sucursales y billetera con retiro del portal.** Con fallas o huecos
> declarados: todo lo demás. App (E8): 35 de 47 casos pasan. Portal y backoffice (E9): las fallas que quedan están abajo.

- **REAL**: contra los 17 servicios, PostgreSQL y Kafka, con datos sintéticos. Dobles: banco, pasarela QR, almacén de archivos y correo.
- **REAL (anterior)**: igual, pero sobre código que después cambió. No vale como cierre: se repite sobre la unión nueva.
- **SIMULADO**: solo hay pruebas de pantalla con respuestas simuladas. Existen en el repositorio; T2 no las corrió hoy.
- **SIN PROBAR**: nadie lo mostró contra servicios.

Commits: **U** = unión local de `e49283b03` (#1162) con #1161 y #1155, 17 servicios · **W** = portal y backoffice en el navegador contra 17 servicios, E9 sobre `9acea03e6` más su rama local (segunda tanda en `69a7178dc1`; tercera en `235a10bbf`, con la unión 8+9) · **L** = última unión `c6bdf535b` con la 250 (`59e8c56a6`) y la 262 (`a8bb4bfea`) unidas en local · **P** = la pantalla real contra servicios, E8 en `e49283b03` · **E** = ensayo final, unión local de dev `09133123a` con #1126 y dos puntas de E17 y E11 · **U6** = todas las ramas sobre dev `e8fe6912c` ·
**K** = #977 en `bca126579` · **A1** = dev `d3d7f9ca5`, `evidencia/celdas-dev.md` de su rama.

## Novedades de la versión 9 (2026-12-30)
**Q** = `dev` del 2026-12-30, 17 servicios y Kong; todo **por pantalla** en la app web. Estas filas reemplazan lo que digan abajo.
Detalle: `evidencia/H3.S5.M10-pantalla-20261230.txt`.
| Qué | Ideal | Límite | Errores |
|---|---|---|---|
| Enlace del grupo | REAL Q: PASA | REAL Q: pedir dos veces PASA. grupo lleno en pantalla: ver versión 13 PASA | REAL Q: enlace inexistente PASA |
| Invitar por número | REAL Q: PASA | REAL Q: repetida se rechaza; **el título dice «No pudimos cargarlo» (NO PASA el texto)** | REAL Q: número corto PASA |
| Recuperar la clave | (versión 8) | REAL Q: no revela si la cuenta existe PASA | REAL Q: clave corta, distinta y código equivocado PASA |
| Cobro del turno | (versión 8) | REAL Q: retirado y sin turnos PASA | REAL Q: `entregas` apagado PASA |

**Versión 10** (mismo día): tres casillas que seguían sin probar se vieron por pantalla en el backoffice contra la pila →
`evidencia/H3.S5.M10-backoffice-20261230.txt`.
| Qué | Ideal | Límite | Errores |
|---|---|---|---|
| Quitar un acceso con la sesión abierta | REAL Q, pantalla: PASA | el doble clic revoca y lo confirma; que sea una sola vez: REAL (v14, dos pedidos a la vez por HTTP) PASA, con la respuesta corregida en esta versión | código equivocado no revoca y conserva el motivo; la sesión quitada ve «Tu sesión venció» PASA |
| Pagar a un proveedor | REAL Q, pantalla: PASA (queda sin asentar: la pila no tiene mes abierto ni cuenta de banco) | doble clic, un pago PASA | importe cero y de más PASA; cuenta recién cambiada, se explica: ver versión 11 |
| Operación: reverso entre dos | REAL Q, pantalla: PASA | doble clic al pedir y al autorizar, uno solo PASA | motivo corto, quien pide no autoriza, ya devuelta PASA; compra entregada no se reversa: REAL (v14) PASA; cuota por QR no se reversa: SIN PROBAR (se miró, sin salida guardada) |

**Versión 11** (2026-12-31): recarga rechazada y entrega que falla, por pantalla, contra la pila local → `../2026-12-31-final-recorridos/evidencia/`
(`h2-recarga-rechazada.*`, `h2-entrega-rechazada.*`). Banco y pasarela siguen siendo dobles.
| Qué | Ideal | Límite | Errores |
|---|---|---|---|
| Cargar con QR: rechazada | — | — | REAL, pantalla (app web y backoffice, claro y oscuro): la app dice que no se acreditó y qué hacer; saldo y libro sin cambios PASA |
| Entrega del turno rechazada por el banco | — | — | REAL, pantalla: aviso en la app, «Cobrar mi turno» y bandeja de desembolsos PASA (**«Cobrar mi turno» NO PASABA** hasta hoy: decía «Autorizada» y «Lista para recibir») |
| Pagar a un proveedor con la cuenta recién cambiada | — | REAL, pantalla: lo explica y no paga PASA | — |

En la entrega rechazada **no se probó** corregir la cuenta y que el envío salga de nuevo. En la bandeja del operador la fila muestra el código del banco y no ofrece ninguna acción.

**Versión 12** (2027-01-01): pagar por QR, por pantalla, en un **emulador Android en la nube** con cámara virtual
(no es un teléfono físico) → `../2026-12-31-emulador-nube/evidencia/pago.txt`, [corrida](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/53093718473).
| Qué | Ideal | Límite | Errores |
|---|---|---|---|
| Pagar por QR (pantalla) | EMULADOR: la cámara lee el QR, confirma y paga Bs 10 PASA | dos toques seguidos y el mismo QR dos veces: un solo débito (600 → 590) PASA | código equivocado no paga; QR ya usado lo dice PASA |

La lectura con la lente de un teléfono físico (foco, luz, ángulo) no está medida.

**Versión 13** (2027-01-01): en el mismo **emulador Android en la nube** (no es un teléfono físico), contra la pila
local → `../2027-01-01-emulador-2/evidencia/emulador.txt`,
[corrida](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/53146971424). Por la decisión del dueño
del 2027-01-01, el emulador vale para ver pantallas y QR (no para iPhone, rendimiento ni prueba de rostro).
| Qué | Ideal | Límite | Errores |
|---|---|---|---|
| Invitación leída con la cámara | EMULADOR: muestra el grupo y su reglamento antes de unirse PASA | grupo completo (por su enlace): lo dice y no ofrece pedir unirse PASA | — |
| Cargar con QR (recorrido `t10`) | EMULADOR: Bs 50, QR de prueba, «Simular pago», acreditada; 590 → 640 PASA | — | — |
| Tienda y ficha del negocio | EMULADOR: PASA | 0 y 4 ofertas, ficha con 1, comercio inexistente, sin compras no hay «Calificar» PASA | servicio de publicidad detenido PASA |

**Versión 14** (2027-01-02): guiones contra la pila de Actions (servicios reales; banco y correo son dobles), corrida
53288598982, 56 de 56. Están en `../2027-01-02-matriz-pila/guiones/`. En la recarga en revisión el registro pendiente se
pone a mano en la base desechable: el proveedor de prueba no sabe cobrar sin acreditar.

**Versión 15** (2027-01-02): la pantalla de la recarga en revisión se vio en el emulador contra la pila (corrida
53304381364, `e07_recarga_en_revision_test`). El cobro sin acreditar se escribe a mano en la base desechable.

**Casillas que siguen «sin probar»** (cada una con su motivo):
- Que el aviso llegue por correo o teléfono y el envío de la alarma: el correo es un doble y la pila no levanta alertas.
- Acuerdo aprobado por Kafka con todo apagado: en `grupos` nada lo consume; solo `garantia` mira la disolución. No se
  publicó el evento a mano.
- Reverso de una cuota pagada por QR: la pila no enciende el pago de cuota por QR.
- Tablero de Proveedores en Grafana: la pila no levanta Grafana.

## Novedades de la versión 8
**N** = `50c9180b7`, 17 servicios, por HTTP salvo donde dice pantalla. Estas filas reemplazan lo que digan abajo.
| Qué | Ideal | Límite | Errores |
|---|---|---|---|
| Recarga pagada sin acreditar | REAL N: PASA | REAL N: cuatro aprobaciones a la vez, una entra | REAL N: rechazar, y quien propone no aprueba |
| Cuota pagada sin aplicar | REAL N: PASA | REAL N: se aplica una vez | REAL N: quien propone no aprueba |
| Recargo con descargo aceptado (261) | REAL N: impago y pagado PASA | REAL N: PASA | REAL N: PASA |
| Pagar a un proveedor (279) | REAL N: PASA. Pantalla: ver versión 10 | REAL N: seis a la vez, un pago | REAL N: de más, cero, sin aprobar y sin permiso PASA |
| Pagos simulados (234) | REAL N, **pantalla**: recarga y retiro PASA | REAL N, pantalla: doble toque, un movimiento | REAL N: rechazo, sin permiso, y perfil de producción sin la función |
| Cuota y otro gasto a la vez | REAL N: PASA | | |
| Entrega del turno, en `7db59ce4c` | REAL: pagada una vez y cuadra; queda sin fecha ni importe entregado | REAL: el aviso del banco repetido y copiado con otro id PASA | Pantalla: ver versión 11 |
| Devoluciones contra el cierre, en `61372503e` | REAL: PASA | REAL: a la vez y después, una sola | REAL: libro y reparto apagados PASA |
| Carga, compra con entrega, retiro y aporte, en `7db59ce4c` | REAL: PASA | REAL: cada pedido dos veces PASA | ver abajo, por fila |
| Enlace del grupo, en `61372503e` | REAL: PASA. Pantalla: ver versión 9 | Pantalla: ver versión 9 | Pantalla: ver versión 9 |
| Planilla de productos | E3 `14a2a3dcd`: PASA | | |
| Quitar un acceso con la sesión abierta (276), en `61372503e` | REAL: cargo y permiso, 0,3 s o menos PASA. Pantalla: ver versión 10 | REAL: aunque se pida no cerrar la sesión, cierra | REAL: quitárselo una misma sin permiso, 403 |
| Invitar por número (302 y #1200), en `7db59ce4c` | REAL: invitar, entrar y revocar PASA. Pantalla: ver versión 9 | REAL: misma clave, otra persona, repetido PASA; un hallazgo informado en privado | REAL: `notificaciones` e `identidad` sin contestar, y sin permiso PASA |

## Dinero
| Pantalla | Ideal | Límite | Errores |
|---|---|---|---|
| Cargar con QR: esperando y acreditada | REAL U `cargar-feliz`. P: PASA | REAL U `cargar-limite`. P: 0,01, tres toques y tres decimales PASA; **pasarse del máximo e importe cero NO PASA** (mensaje genérico o que no corresponde) | REAL U `cargar-peor` y banco sin contestar. P: sin conexión, respuesta perdida y sesión revocada PASA. SIMULADO 429 y servicio apagado (503): `apps/movil/test/widget/dinero_con_limite_o_servicio_caido_test.dart` |
| Cargar con QR: rechazada (ver versión 11) | REAL U: saldo igual, puede pedir otra. Pantalla: PASA (versión 11) | REAL U: respuesta del banco perdida, una sola orden | Pantalla: rechazo PASA (versión 11) |
| Cargar con QR: vencida o pagada tarde | REAL en `32b835128` (#1186): vence sin pagarse, saldo igual; pagada sobre la hora o después de vencer, se acredita una vez. P (E8, `a73a719e6`): vence, el banco confirma después, se acredita una vez y al volver a entrar lo dice PASA; si la persona se queda en la pantalla no cambia sola | REAL `32b835128`: confirmación doble, QR viejo y nuevo, importe distinto a revisión. REAL (v14): la orden dice `EN_REVISION` y cuánto, y no ofrece el QR otra vez. REAL (v15), emulador contra la pila: la app dice «Recibimos tu pago, lo estamos revisando. No pagues de nuevo» con Bs 50 y sin el QR PASA | REAL `32b835128`: banco mudo, respuesta perdida, segundo cobro del banco. El aviso se crea; que llegue por correo o teléfono y el envío de la alarma: SIN PROBAR. P: **una recarga sin QR NO PASA** (recuadro gris) |
| Retirar con código | REAL U `retirar-feliz`. P: pedir, acreditar y rechazo del banco PASA; **registrar la cuenta donde cobra NO PASA**, condición 208 | REAL U `retirar-limite`. P: varios toques y saldo justo PASA; **pasarse del máximo NO PASA** (mensaje genérico) | REAL U `retirar-peor`. P: código equivocado, respuesta perdida, pedido que nunca llegó y app cerrada PASA. SIMULADO 429 y servicio apagado (503): `apps/movil/test/widget/dinero_con_limite_o_servicio_caido_test.dart` |
| Pagar por QR | REAL U `qr-feliz` | REAL U `qr-limite` | REAL U `qr-peor`; misma clave con otro código PASA. Pantalla: ver versión 12 (emulador) |
| Transferir | REAL U `transferir-feliz`. P: PASA | REAL U `transferir-limite`; a una misma persona se rechaza. P: **pasarse del máximo NO PASA** (dice que no sabe si salió, y no movió nada) | REAL U `transferir-peor`, `grupos` apagado, nombre repetido, misma clave con otro código. P: respuesta perdida y app cerrada PASA; **nombre inexistente NO PASA** (mensaje que no corresponde) |
| Extracto | REAL (anterior) E15 en `75197db70`: PDF y planilla cierran con la app y el libro. P: **NO PASA** para hoy y días sin cierre diario (mensaje genérico) | Parcial: REAL (anterior) 0, 1 y 5 movimientos. Muchos y cambio de mes: solo integración con PostgreSQL | Parcial: REAL (anterior) ajeno 422, sin sesión 401, identidad apagada 503 sin emitir. SIMULADO la lectura que falla y se reintenta: `apps/movil/test/widget/pantalla_extracto_test.dart` |
| Cuota | REAL E. P: el dinero bien; **la pantalla NO PASA** (queda «en proceso» aunque se pagó en 1,2 s) | REAL E: seis toques, cuota y otro gasto a la vez | REAL E. P: respuesta perdida y app cerrada PASA |
| Cobro del turno | REAL E. P: PASA, de Programada a Entregada | Pantalla: ver versión 9 | Pantalla: ver versión 9 |
| Traspasar mi cupo (apagado en TEST) | REAL en `4452dfc2a` por HTTP. P (E8, app y `grupos` sobre dev `f1bf21630`, lo demás en `e49283b03`): la tarjeta dice «Todavía no está disponible», tocarla no pide nada y no figura como botón PASA. Disolver y reemplazar no aparecen en la lista ni en el detalle de grupos | P (E8, `a73a719e6`): quien organiza ve lo mismo y ningún botón de disolver ni reemplazar PASA. REAL (v14), grupo en curso y reglamento firmado: proponer traspaso o disolución y traspasar por fuera se rechazan, sin rastro PASA | REAL en `4452dfc2a`: el servidor lo rechaza aunque se pida por fuera de la app. SIN PROBAR un acuerdo aprobado por Kafka con todo apagado |
| Recuperar la clave | P: código malo y bueno, clave vieja y nueva PASA (código del correo: doble) | Pantalla: ver versión 9 | Pantalla: ver versión 9 |

## Tienda
| Pantalla | Ideal | Límite | Errores |
|---|---|---|---|
| Tienda y producto | REAL U `e`, `corr`: publicado, se ve, se compra | Parcial REAL U: comprar desde una pantalla vieja se rechaza. EMULADOR (v13): tienda sin resultados (0) y con 4 ofertas, ficha con 1 PASA | EMULADOR (v13): tienda con el servicio apagado lo dice y deja reintentar PASA |
| Negocio (ficha) | EMULADOR (v13): PASA | EMULADOR (v13): un comercio que no existe lo dice PASA | EMULADOR (v13): servicio apagado PASA |
| Mis compras: comprar, recibir, deshacer | REAL U `e`. P: comprar, cancelar y entregar con el código de la pantalla PASA (sin fotos) | REAL U `compra-limite`. P: varios toques y sin saldo PASA | REAL U `r1`, `r5` a `r8`: núcleo o publicidad mueren, respuesta perdida. P: respuesta perdida y app cerrada PASA. **NO PASA** con `tarifas` apagado (arreglo de E3 sin publicar) |
| Calificar | P: PASA, y tapa un teléfono escrito en la reseña | P: dos veces PASA (no se ofrece). EMULADOR (v13): sin haber comprado no se ofrece PASA | REAL (v14): antes de recibir, compra ajena, 0 y 6 estrellas, texto largo y segunda vez: cada uno rechazado PASA |
| Chat | REAL (anterior) U6 `e`, `adj`. P: la persona escribe PASA; REAL L `262`: foto y audios llegan iguales a quien los manda PASA; **al negocio NO le llegan todavía**, por lo mismo que no puede contestar; **el negocio contesta NO PASA** (404: a su bandeja no llega quiénes son sus miembros; también por HTTP en U) | REAL L: foto repetida, archivo disfrazado, audio de más de 5 MB; nadie ajeno los baja, tampoco pidiendo el enlace PASA | REAL L: servicio muerto entre la foto y el mensaje, uno solo PASA; **almacén caído NO PASA** (el primer pedido espera de 38 a 71 s, condición 283). P: respuesta perdida, un solo mensaje PASA |
| Avisos y sus preferencias | P: **NO PASA**: seis avisos en el servidor y la campana vacía. Preferencias: SIMULADO | REAL (v14): límite de la página 1 y 100, marcar dos veces, apagar el visto dos veces PASA | REAL (v14): fuera de límite, cursor a medias, sin sesión, aviso o conversación ajenos PASA |

## Portal del negocio
| Pantalla | Ideal | Límite | Errores |
|---|---|---|---|
| Ventas y entrega con código | W: PASA | W: dos toques, filtro vacío, cajero de una sucursal PASA | W: código malo, sin conexión, respuesta perdida, publicidad apagada, sesión revocada PASA. NO PASA de `tarifas` apagado, por HTTP |
| Billetera y retiro del negocio | W: PASA | W: dos toques, 0,01, saldo justo, de más PASA; tope diario y dos pestañas con montos distintos PASA con los arreglos de E9 (sin ellos, dos órdenes en 2 de 3) | W: respuesta perdida, reingreso, dos pestañas, núcleo apagado y demasiados pedidos (429): siempre una orden, PASA |
| Productos | W: crear con imagen PASA; REAL U `corr`: moderación y corrección | W: **tope del paquete NO PASA** (mensaje genérico) y **título largo a 360 px NO PASA** (ensancha la página); las dos de E3. Planilla: 501 filas, dos toques y tope sin crear a medias PASA; la plantilla bajada del portal y guardada en XLSX PASA en `235a10bbf`; **guardada como CSV NO PASA** (rechaza todos los precios) | W: imagen disfrazada, sin conexión y planilla con errores, disfrazada o con respuesta perdida PASA |
| Sucursales | W: PASA | W: tope del plan, latitud imposible, nombre repetido PASA | W: PASA. REAL U: 403 al subusuario |

## Backoffice y resto
| Pantalla | Ideal | Límite | Errores |
|---|---|---|---|
| Alta de negocio | W: los siete pasos con dos operadoras PASA | W: NIT repetido, más de 100 % y dos toques PASA; **dos guardados a 50 ms NO PASA**, arreglo de E7 en camino | W: archivo disfrazado, sin conexión, respuesta perdida, quien carga no aprueba, Cumplimiento apagado PASA |
| Autenticador | W: QR, activar, entrar PASA | W: respaldo usado dos veces PASA | W: código malo PASA. SIMULADO cambiar de autenticador (`apps/backoffice/src/app/rutas/perfil/pantalla-de-autenticador.spec.ts`) y el refresco de una sesión vencida, sin pantalla (`apps/backoffice/src/app/nucleo/sesion.interceptor.spec.ts`) |
| Roles | W: asignar y revocar PASA | W: dos toques, repetido, incompatibles, quitarse el propio, y dos administradores que se quitan el rol a la vez (queda uno) PASA; **aprobar un rol incompatible NO PASA** (el servidor lo frena y la pantalla no dice nada) | W: código malo, respuesta perdida, sin permiso PASA |
| Operación | Parcial: REAL (anterior) reverso con dos personas `r10`. W: las pantallas abren con siete roles, sin errores; no se operó cada una. Los tickets de soporte llegan con la unión 8+9 | REAL (v14): el mismo reverso pedido y autorizado dos veces a la vez entra una; quitar un acceso dos veces a la vez, uno solo. Compra entregada: el reverso se rechaza PASA | W: con el núcleo apagado, aviso y reintento PASA |
| Proveedores y ERP | (versión 10: el pago a proveedor por pantalla PASA) REAL: compra, pago, cobro y anulación con Kafka, un asiento cada uno (unión con `7f590752d`). W: aprobar una orden PASA; pagar NO PASABA hasta la versión 10 | REAL: evento repetido, otro importe, mes cerrado. W, con el acceso agregado a mano: dos toques y pagar de más PASA; importe cero NO PASABA hasta la versión 10 | REAL: núcleo apagado. W: respuesta perdida PASA. Falta la alarma de lo que queda en espera (condición 217) |
| Grafana | W: tableros de E6 (`-h29`): 33 de 42 consultas con datos y ninguna con error PASA. Tablero de Proveedores: SIN PROBAR | SIN PROBAR | W: una falla provocada se ve PASA |

Además del pedido, probado hoy en E, con el segundo factor encendido y cuadre: pagar la cuota, seis toques, cuota y otro gasto a la vez, entrega del turno, irse y volver.

## Fallas de pantalla con dueña, a repetir cuando se unan
| Falla | Dueña |
|---|---|
| Registrar la cuenta donde se cobra; la cuota queda «en proceso» | E2, condición 208 |
| Recarga sin QR: recuadro gris en vez de un mensaje | E2, condición 245 |
| La campana de avisos, vacía | E8, condición 215 |
| El negocio no puede contestar el chat | E7, condición 120 |
| Las fotos y audios del chat no se ven en `dev`: falta la parte del servidor, ya probada en L | E5, condición 262; al negocio le falta además la 120 |
| Almacén de archivos caído: el primer pedido espera demasiado | E10, condición 283 |
| Extracto de hoy o de un día sin cierre | E15, #1168 (a confirmar) |
| Tope del paquete y título largo en Productos; planilla guardada como CSV | E3 |
| Aprobar un rol incompatible: la pantalla no dice nada | E13 |
| Pagar a un proveedor: ningún rol puede desde la pantalla; importe cero con mensaje genérico | E14, condición 279 |
| Dos guardados casi juntos en el alta | E7 |

## Orden para cerrar los huecos
1. HECHO por HTTP: cargar, retirar, transferir, QR, compra y retiro del negocio sobre la unión, con cuadre.
2. HECHO: misma clave y otro código en retiro, transferencia y QR. Falta la cuota, que pide segundo factor en la corrida 9.
3. HECHO por HTTP: recarga vencida, pagada tarde y rechazada. Falta su pantalla. Extracto con 0, 1 y muchos.
4. Calificar, ficha del negocio, preferencias de avisos, roles, proveedores, Grafana.
5. La pantalla real contra los servicios, empezando por cargar y retirar.
