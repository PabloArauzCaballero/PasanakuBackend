# Matriz de lo mostrado · versión 2 (2026-12-25, 20:35 UTC)

> **Ninguna fila está cerrada todavía.** Contra servicios y **tocando la pantalla** solo se probaron el autenticador del backoffice, cargar,
> retirar, transferir y comprar; 27 de 33 casos pasan en las últimas cuatro. Lo demás real se ejercitó por HTTP, a través de Kong, y su pantalla se probó con respuestas simuladas.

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
| Extracto | REAL (anterior) E15 en `75197db70`: PDF y planilla cierran con la app y el libro; comprobación pública. Pantalla: SIMULADO | Parcial: REAL (anterior) 0, 1 y 5 movimientos. Muchos y cambio de mes: solo integración con PostgreSQL | Parcial: REAL (anterior) ajeno 422, sin sesión 401, identidad apagada 503 sin emitir. SIN PROBAR núcleo apagado |

## Tienda
| Pantalla | Ideal | Límite | Errores |
|---|---|---|---|
| Tienda y producto | REAL U `e`, `corr`: publicado, se ve, se compra | Parcial REAL U: comprar desde una pantalla vieja se rechaza. SIN PROBAR listas de 0, 1 y muchas | SIN PROBAR: tienda con el servicio apagado |
| Negocio (ficha) | SIMULADO | SIN PROBAR | SIN PROBAR |
| Mis compras: comprar, recibir, deshacer | REAL U `e`. P: comprar, cancelar y entregar con el código de la pantalla PASA (sin fotos) | REAL U `compra-limite`. P: varios toques y sin saldo PASA | REAL U `r1`, `r5` a `r8`: núcleo o publicidad mueren, respuesta perdida. P: respuesta perdida y app cerrada PASA. **NO PASA** con `tarifas` apagado (arreglo de E3 sin publicar) |
| Calificar | SIMULADO | SIN PROBAR: dos veces, sin haber comprado | SIN PROBAR |
| Chat | REAL (anterior) U6 `e`, `adj` | REAL (anterior) U6 `adj`: foto repetida, archivo disfrazado | REAL (anterior) U6 `adj`: almacén colgado, servicio muerto, persona ajena |
| Avisos y sus preferencias | Parcial: REAL (anterior) aviso «te tocó la bolsa», uno solo aunque el evento se repita (#1114). Preferencias: SIMULADO | SIN PROBAR | SIN PROBAR |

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
| Proveedores | SIMULADO. La factura solo se probó hasta el rechazo de quien la cargó | SIN PROBAR | SIN PROBAR |
| Grafana | SIN PROBAR: los tableros nunca se abrieron con datos de los servicios. Solo la alarma de compras trabadas disparó y se resolvió | SIN PROBAR | SIN PROBAR |

Además del pedido, probado hoy en E, con el segundo factor encendido y cuadre: pagar la cuota, seis toques, cuota y otro gasto a la vez, entrega del turno, irse y volver.

## Orden para cerrar los huecos
1. Unión nueva (la de E1 con #1161 y #1155): repetir cargar, retirar, QR, compra y retiro del negocio, con cuadre después de cada error.
2. Misma clave y otro código, con respuesta perdida y con pedido que nunca llegó: retiro, transferencia, QR y cuota.
3. Recarga vencida, pagada tarde y rechazada; extracto con 0, 1 y muchos.
4. Calificar, ficha del negocio, preferencias de avisos, roles, proveedores, Grafana.
5. La pantalla real contra los servicios, empezando por cargar y retirar.
