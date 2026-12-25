# Matriz de lo mostrado · versión 1 (2026-12-25, 19:20 UTC)

> **Ninguna fila tiene los tres escenarios completos.** Y salvo el autenticador del backoffice, todo lo real se ejercitó por HTTP, a través de
> Kong, no tocando la pantalla: la pantalla se probó con respuestas simuladas. La unión pantalla + servicio está sin probar en todas las demás.

- **REAL**: contra los 17 servicios, PostgreSQL y Kafka, con datos sintéticos. Dobles: banco, pasarela QR, almacén de archivos y correo.
- **REAL (anterior)**: igual, pero sobre código que después cambió. No vale como cierre: se repite sobre la unión nueva.
- **SIMULADO**: solo hay pruebas de pantalla con respuestas simuladas. Existen en el repositorio; T2 no las corrió hoy.
- **SIN PROBAR**: nadie lo mostró contra servicios.

Commits: **E** = ensayo final, unión local de dev `09133123a` con #1126 y dos puntas de E17 y E11 · **U6** = todas las ramas sobre dev `e8fe6912c` ·
**K** = #977 en `bca126579` · **A1** = dev `d3d7f9ca5`, `evidencia/celdas-dev.md` de su rama.

## Dinero
| Pantalla | Ideal | Límite | Errores |
|---|---|---|---|
| Cargar con QR: esperando y acreditada | REAL (anterior) U6 `cargar-feliz`; A1 D1 | REAL (anterior) U6 `cargar-limite`: 0,00, 0,01, tope, un centavo de más, seis avisos a la vez | REAL (anterior) U6 `cargar-peor`: el servicio muere al pedir y al acreditar; una sola acreditación. Falta 401, 429 y sin conexión |
| Cargar con QR: rechazada | SIMULADO: el pago de prueba solo sabe acreditar | SIN PROBAR | SIN PROBAR |
| Cargar con QR: vencida | SIMULADO | SIN PROBAR: vence justo al pagarla | SIN PROBAR: pagada tarde (#1107) |
| Retirar con código | REAL E `retirar-feliz`, con rechazo del banco | REAL E `retirar-limite`: centavo de más, tope, seis toques, dos a la vez por todo, cuarto del día | REAL E `retirar-peor`: muere al pedir y al avisar el banco. Falta repetir con la misma clave y otro código |
| Pagar por QR | REAL E `qr-feliz`, `b` | REAL E `qr-limite`: usado, alterado, otro importe, seis toques, dos a la vez | REAL E `qr-peor`: núcleo muerto y publicidad apagada |
| Extracto | REAL (anterior) E15 en `75197db70`: PDF y planilla cierran con la app y el libro; comprobación pública. Pantalla: SIMULADO | Parcial: REAL (anterior) 0, 1 y 5 movimientos. Muchos y cambio de mes: solo integración con PostgreSQL | Parcial: REAL (anterior) ajeno 422, sin sesión 401, identidad apagada 503 sin emitir. SIN PROBAR núcleo apagado |

## Tienda
| Pantalla | Ideal | Límite | Errores |
|---|---|---|---|
| Tienda y producto | REAL (anterior) U6 `e`, `corr`: publicado, se ve, se compra | Parcial: comprar desde una pantalla vieja se rechaza. SIN PROBAR listas de 0, 1 y muchas | SIN PROBAR: tienda con el servicio apagado |
| Negocio (ficha) | SIMULADO | SIN PROBAR | SIN PROBAR |
| Mis compras: comprar, recibir, deshacer | REAL (anterior) K `e`, `desh` | REAL (anterior) U6 `compra-limite`, K `desh`: saldo para una, seis cancelaciones, entregar y cancelar a la vez | REAL (anterior) U6 `r1`, `r5` a `r9`: núcleo o publicidad mueren, respuesta perdida, otro código. **NO PASA** con `tarifas` apagado: la plata queda apartada varios minutos y se paga sola una vez (arreglo de E3 sin publicar) |
| Calificar | SIMULADO | SIN PROBAR: dos veces, sin haber comprado | SIN PROBAR |
| Chat | REAL (anterior) U6 `e`, `adj` | REAL (anterior) U6 `adj`: foto repetida, archivo disfrazado | REAL (anterior) U6 `adj`: almacén colgado, servicio muerto, persona ajena |
| Avisos y sus preferencias | Parcial: REAL (anterior) aviso «te tocó la bolsa», uno solo aunque el evento se repita (#1114). Preferencias: SIMULADO | SIN PROBAR | SIN PROBAR |

## Portal del negocio
| Pantalla | Ideal | Límite | Errores |
|---|---|---|---|
| Ventas y entrega con código | REAL (anterior) U6 `e` | Parcial: cajero de otra sucursal, código equivocado | Parcial: REAL (anterior) U6 `r1`, `r8`; mismo NO PASA de `tarifas` |
| Billetera y retiro del negocio | REAL (anterior) U6 `rn` | REAL (anterior) U6 `rn2`: seis a la vez, código de otro monto | REAL (anterior) U6 `rn`: núcleo muerto a mitad |
| Productos | REAL (anterior) U6 `corr`: alta, moderación, corrección | SIN PROBAR: textos largos, planilla con errores | Parcial: subusuario sin permiso 403 y negocio ajeno (K `otro`) |
| Sucursales | REAL (anterior) K `d` | REAL (anterior) K `d`: tope de sucursales del plan | Parcial: 403 al subusuario |

## Backoffice y resto
| Pantalla | Ideal | Límite | Errores |
|---|---|---|---|
| Alta de negocio | REAL (anterior) K `d`, `kyb`, por HTTP. Pantalla por pasos: SIMULADO | REAL (anterior) K `kyb`: beneficiario en lista por documento o nombre, pasaporte | Parcial: quien cargó no aprueba. SIN PROBAR listas no disponibles |
| Autenticador | REAL (anterior), **en la pantalla**: QR, activar, entrar | REAL (anterior): código de respaldo usado dos veces | Parcial: código equivocado. SIN PROBAR sesión vencida en la pantalla |
| Roles | Parcial: REAL (anterior), se recorrió el menú con cada rol en la pantalla; asignar y quitar: SIMULADO | SIN PROBAR: quitarse el propio rol, último administrador | SIN PROBAR |
| Operación | Parcial: REAL (anterior) soporte `f` y reverso con dos personas `r10`. Recargas, retiros y custodia: solo se abrieron | SIN PROBAR | Parcial: núcleo muerto al autorizar un reverso (`m2`) |
| Proveedores | SIMULADO. La factura solo se probó hasta el rechazo de quien la cargó | SIN PROBAR | SIN PROBAR |
| Grafana | SIN PROBAR: los tableros nunca se abrieron con datos de los servicios. Solo la alarma de compras trabadas disparó y se resolvió | SIN PROBAR | SIN PROBAR |

Además del pedido, probado hoy en E, con el segundo factor encendido y cuadre: pagar la cuota, seis toques, cuota y otro gasto a la vez, entrega del turno, irse y volver.

## Orden para cerrar los huecos
1. Unión nueva (la de E1 con #1161 y #1155): repetir cargar, retirar, QR, compra y retiro del negocio, con cuadre después de cada error.
2. Misma clave y otro código, con respuesta perdida y con pedido que nunca llegó: retiro, transferencia, QR y cuota.
3. Recarga vencida, pagada tarde y rechazada; extracto con 0, 1 y muchos.
4. Calificar, ficha del negocio, preferencias de avisos, roles, proveedores, Grafana.
5. La pantalla real contra los servicios, empezando por cargar y retirar.
