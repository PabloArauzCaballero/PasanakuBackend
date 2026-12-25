# Matriz de lo mostrado · versión 3 (2026-12-25, 21:25 UTC)

> **Ninguna fila está cerrada todavía.** E8 tocó la pantalla de la app contra servicios reales: 35 de 47 casos pasan. Las del portal y casi todo el
> backoffice siguen sin tocarse contra servicios. Lo demás real se ejercitó por HTTP, a través de Kong.

- **REAL**: contra los 17 servicios, PostgreSQL y Kafka, con datos sintéticos. Dobles: banco, pasarela QR, almacén de archivos y correo.
- **REAL (anterior)**: igual, pero sobre código que después cambió. No vale como cierre: se repite sobre la unión nueva.
- **SIMULADO**: solo hay pruebas de pantalla con respuestas simuladas. Existen en el repositorio; T2 no las corrió hoy.
- **SIN PROBAR**: nadie lo mostró contra servicios.

Commits: **U** = unión local de `e49283b03` (#1162) con #1161 y #1155, 17 servicios · **P** = la pantalla real contra servicios, E8 en `e49283b03` · **E** = ensayo final, unión local de dev `09133123a` con #1126 y dos puntas de E17 y E11 · **U6** = todas las ramas sobre dev `e8fe6912c` ·
**K** = #977 en `bca126579` · **A1** = dev `d3d7f9ca5`, `evidencia/celdas-dev.md` de su rama.

## Dinero
| Pantalla | Ideal | Límite | Errores |
|---|---|---|---|
| Cargar con QR: esperando y acreditada | REAL U `cargar-feliz`. P: PASA | REAL U `cargar-limite`. P: 0,01, tres toques y tres decimales PASA; **pasarse del máximo e importe cero NO PASA** (mensaje genérico o que no corresponde) | REAL U `cargar-peor` y banco sin contestar. P: sin conexión, respuesta perdida y sesión revocada PASA. SIN PROBAR 429 y servicio apagado |
| Cargar con QR: rechazada | REAL U: saldo igual, puede pedir otra. Pantalla: SIMULADO | REAL U: respuesta del banco perdida, una sola orden | Pantalla: SIN PROBAR |
| Cargar con QR: vencida | REAL U: vence sin pagarse, saldo igual. Pantalla: SIMULADO | **NO PASA**, condición 203 | **NO PASA**, condición 203 |
| Retirar con código | REAL U `retirar-feliz`. P: pedir, acreditar y rechazo del banco PASA; **registrar la cuenta donde cobra NO PASA**, condición 208 | REAL U `retirar-limite`. P: varios toques y saldo justo PASA; **pasarse del máximo NO PASA** (mensaje genérico) | REAL U `retirar-peor`. P: código equivocado, respuesta perdida, pedido que nunca llegó y app cerrada PASA. SIN PROBAR 429 y servicio apagado |
| Pagar por QR | REAL U `qr-feliz` | REAL U `qr-limite` | REAL U `qr-peor`; misma clave con otro código PASA. Pantalla: SIN PROBAR |
| Transferir | REAL U `transferir-feliz`. P: PASA | REAL U `transferir-limite`; a una misma persona se rechaza. P: **pasarse del máximo NO PASA** (dice que no sabe si salió, y no movió nada) | REAL U `transferir-peor`, `grupos` apagado, nombre repetido, misma clave con otro código. P: respuesta perdida y app cerrada PASA; **nombre inexistente NO PASA** (mensaje que no corresponde) |
| Extracto | REAL (anterior) E15 en `75197db70`: PDF y planilla cierran con la app y el libro. P: **NO PASA** para hoy y días sin cierre diario (mensaje genérico) | Parcial: REAL (anterior) 0, 1 y 5 movimientos. Muchos y cambio de mes: solo integración con PostgreSQL | Parcial: REAL (anterior) ajeno 422, sin sesión 401, identidad apagada 503 sin emitir. SIN PROBAR núcleo apagado |
| Cuota | REAL E. P: el dinero bien; **la pantalla NO PASA** (queda «en proceso» aunque se pagó en 1,2 s) | REAL E: seis toques, cuota y otro gasto a la vez | REAL E. P: respuesta perdida y app cerrada PASA |
| Cobro del turno | REAL E. P: PASA, de Programada a Entregada | SIN PROBAR en pantalla | SIN PROBAR en pantalla |
| Recuperar la clave | P: código malo y bueno, clave vieja y nueva PASA (código del correo: doble) | SIN PROBAR | SIN PROBAR |

## Tienda
| Pantalla | Ideal | Límite | Errores |
|---|---|---|---|
| Tienda y producto | REAL U `e`, `corr`: publicado, se ve, se compra | Parcial REAL U: comprar desde una pantalla vieja se rechaza. SIN PROBAR listas de 0, 1 y muchas | SIN PROBAR: tienda con el servicio apagado |
| Negocio (ficha) | SIMULADO | SIN PROBAR | SIN PROBAR |
| Mis compras: comprar, recibir, deshacer | REAL U `e`. P: comprar, cancelar y entregar con el código de la pantalla PASA (sin fotos) | REAL U `compra-limite`. P: varios toques y sin saldo PASA | REAL U `r1`, `r5` a `r8`: núcleo o publicidad mueren, respuesta perdida. P: respuesta perdida y app cerrada PASA. **NO PASA** con `tarifas` apagado (arreglo de E3 sin publicar) |
| Calificar | P: PASA, y tapa un teléfono escrito en la reseña | P: dos veces PASA (no se ofrece). SIN PROBAR sin haber comprado | SIN PROBAR |
| Chat | REAL (anterior) U6 `e`, `adj`. P: la persona escribe PASA; **el negocio contesta NO PASA** (404: a su bandeja no llega quiénes son sus miembros; también por HTTP en U) | REAL (anterior) U6 `adj`: foto repetida, archivo disfrazado | REAL (anterior) U6 `adj`. P: respuesta perdida, un solo mensaje PASA |
| Avisos y sus preferencias | P: **NO PASA**: seis avisos en el servidor y la campana vacía. Preferencias: SIMULADO | SIN PROBAR | SIN PROBAR |

## Portal del negocio
| Pantalla | Ideal | Límite | Errores |
|---|---|---|---|
| Ventas y entrega con código | REAL U `e` | Parcial REAL U: cajero de otra sucursal, código equivocado | Parcial REAL U: `r1`, `r8`; mismo NO PASA de `tarifas` |
| Billetera y retiro del negocio | REAL U `rn` | REAL U `rn2`: seis a la vez, código de otro monto | REAL U `rn`: núcleo muerto a mitad, código inventado, cuenta recién agregada |
| Productos | REAL U `corr`: alta, moderación, corrección | SIN PROBAR: textos largos, planilla con errores | Parcial: REAL U subusuario sin permiso 403; negocio ajeno (K `otro`) |
| Sucursales | REAL U `d` | REAL U `d`: tope de sucursales del plan | Parcial REAL U: 403 al subusuario |

## Backoffice y resto
| Pantalla | Ideal | Límite | Errores |
|---|---|---|---|
| Alta de negocio | REAL (anterior) K `d`, `kyb`, por HTTP. Pantalla por pasos: SIMULADO | REAL (anterior) K `kyb`: beneficiario en lista por documento o nombre, pasaporte | Parcial: quien cargó no aprueba. SIN PROBAR listas no disponibles |
| Autenticador | REAL (anterior), **en la pantalla**: QR, activar, entrar | REAL (anterior): código de respaldo usado dos veces | Parcial: código equivocado. SIN PROBAR sesión vencida en la pantalla |
| Roles | Parcial: REAL (anterior), se recorrió el menú con cada rol en la pantalla; asignar y quitar: SIMULADO | SIN PROBAR: quitarse el propio rol, último administrador | SIN PROBAR |
| Operación | Parcial: REAL (anterior) reverso con dos personas `r10`. **Los tickets de soporte no están en `dev` ni en la unión** (rama de E5): solo se probaron en U6. Recargas, retiros y custodia: solo se abrieron | SIN PROBAR | Parcial: núcleo muerto al autorizar un reverso (`m2`) |
| Proveedores y ERP | REAL: compra, pago, cobro y anulación con Kafka, un asiento cada uno (unión con `7f590752d`). Pantalla: SIMULADO | REAL: evento repetido, otro importe, mes cerrado | REAL: núcleo apagado. Falta la alarma de lo que queda en espera (condición 217) |
| Grafana | SIN PROBAR: los tableros nunca se abrieron con datos de los servicios. Solo la alarma de compras trabadas disparó y se resolvió | SIN PROBAR | SIN PROBAR |

Además del pedido, probado hoy en E, con el segundo factor encendido y cuadre: pagar la cuota, seis toques, cuota y otro gasto a la vez, entrega del turno, irse y volver.

## Fallas de pantalla con dueña, a repetir cuando se unan
| Falla | Dueña |
|---|---|
| Registrar la cuenta donde se cobra; la cuota queda «en proceso» | E2, condición 208 |
| La campana de avisos, vacía | E8, condición 215 |
| El negocio no puede contestar el chat | E7, condición 120 |
| Extracto de hoy o de un día sin cierre | E15, #1168 (a confirmar) |

## Orden para cerrar los huecos
1. HECHO por HTTP: cargar, retirar, transferir, QR, compra y retiro del negocio sobre la unión, con cuadre.
2. HECHO: misma clave y otro código en retiro, transferencia y QR. Falta la cuota, que pide segundo factor en la corrida 9.
3. Recarga vencida, pagada tarde y rechazada; extracto con 0, 1 y muchos.
4. Calificar, ficha del negocio, preferencias de avisos, roles, proveedores, Grafana.
5. La pantalla real contra los servicios, empezando por cargar y retirar.
