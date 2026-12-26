# Las condiciones de TEST, en grupos

Foto del 2026-12-26 01:27 UTC. Sale de `ensayo/tres-grupos.py`, cruzando la matriz con los PR y con el último veredicto escrito de cada revisora. Los pares condición–PR los
puse yo leyendo títulos y veredictos. Donde no pude enlazarla con un PR, va a «sin aprobar».

| Grupo | Cuántas |
|---|---|
| 1. Ya fusionada en `dev` | 67 |
| 2. Aprobada, esperando CI y fusión | 35 |
| 3. Todavía sin aprobar | 37: 30 en revisión, 1 en trabajo y 6 esperando al usuario |
| 4. No dependen de un PR: se cierran en el servidor o en la pasada final | 13 |
| **Total** | **152** |

**Capacidad de TEST:** con la casilla actual, unos 7 grupos completos de 4 personas por día, si nadie usa autenticador (28 códigos por grupo; contado por E17 en el código, no medido). Con autenticador no se gasta correo: quien prueba lo
activa antes de empezar.

En el grupo 2, a varias les cambió la punta después de la aprobación (por unir `dev`): la revisora tiene que confirmarla.

## 1. Ya fusionada en `dev`

- **4** · Abrir el segundo factor con `svc_identidad` (#982)
- **5** · La app conserva la clave ante un 409 en proceso (#996)
- **6** · El comercio cobra con `tarifas` real (#1034)
- **9** · Rescate de inversión, o inversiones apagadas (#1007)
- **10** · #991 antes que #976; sin tarifas cargadas (#1034 y #1036)
- **11** · `CONTACTO_LLAVES` y tópicos (#1070; falta cargar la llave en el servidor)
- **15** · `auto-offset-reset: earliest` en todo servicio con oyente (#1070)
- **16** · Convivencia de #977 apagada (#1033, R5 y R2; va en #1162)
- **17** · Fondo de garantía: reverso antes que recargo (#1002)
- **20** · Datos personales de la semilla (#994)
- **29** · Un mes cerrado no acepta asientos (#1075)
- **31** · Tras una entrega, la billetera del grupo coincide con el mayor (#1043)
- **33** · Recuperar la clave sin haber ingresado (#1080)
- **34** · Datos del registro validados en el servidor (#1098, dentro de #1173)
- **35** · El bloqueo por claves malas no deja afuera a la dueña (#1163, dentro de #1173)
- **39** · El balance incluye los asientos automáticos, también los viejos sin período (#1075)
- **40** · Pagar una cuota sin saldo suficiente no responde «pagado» (#1052; en TEST rige con la app de E2 `-h4`)
- **42** · La devolución a quien deja un grupo se paga de verdad (#1159)
- **43** · `crear-topicos.sh` crea la cola de error de todos los oyentes (#1069)
- **44** · Una cuenta suspendida puede pagar sus cuotas (#1045)
- **49** · El pago automático de cuotas funciona de punta a punta, o no se puede activar (#1040)
- **51** · Un grupo llega a su fin de verdad, y quien ya cobró no puede retirarse como si no (#1048)
- **52** · A quien se retira se le anulan las cuotas futuras y no cae en mora por ellas (#1159)
- **55** · El cierre de mes nunca sella un total distinto al del libro, y el sistema rechaza cerrar un mes hasta que E15 `-h3` esté en la misma versión (#1029 y #1075)
- **57** · Desplegado, un servicio no arranca sin su cuenta de servicio y dice qué variable falta (#1099 y #1051)
- **62** · Quien espera cobrar recibe un aviso cuando falta un aporte (#1097)
- **64-A** · Reemplazar a un integrante y disolver un grupo quedan apagados en TEST, con error claro; lo cubre la 185 (la cubre la 185; T2 comprobó en ejecución, sobre 4452dfc2a, que están apagados. El resto es la 237, de producción)
- **66-A** · A quien se le abre un expediente le llega el aviso con la fecha límite; sin aviso guardado, el plazo no corre ni queda firme (#1065)
- **67** · Dos operaciones cruzadas sobre las mismas cuentas del libro no se traban (#1053)
- **72** · Un interruptor de dinero o seguridad mal escrito no deja arrancar, y nunca apaga una protección en silencio (#1054)
- **73** · A quien se retiró del grupo nunca se le paga el pozo; la plata de su turno queda retenida (#1048)
- **77** · El personal de todos los departamentos, Comercial y Ejecutivo incluidos, puede usar su segundo factor (#1072)
- **79** · Una transferencia no acepta decir que paga una cuota (#1057)
- **80** · La persona recibe aviso si su cobro, retiro o recarga se rechaza, y si se carga o cambia su cuenta de cobro (#1097)
- **83** · No se puede transferir a un grupo sin decir qué cuota: se rechaza y lleva a pagarla (#1057)
- **90** · Repetir un retiro en proceso devuelve el mismo retiro, sin error y sin saldo apartado de más (#1063)
- **91** · El portal muestra la cuenta para retirar (#1063)
- **96** · Los avisos de turno acreditado, grupo completo y sorteo llegan a cada integrante (#1089)
- **101** · Los hallazgos viejos del escaneo de secretos están revisados uno por uno (#1077)
- **103** · El correo se reparte por prioridad y con tope diario antes de prender los avisos de seguridad (#1083, dentro de #1097)
- **106** · El tope de la cuenta sube al aprobarse la diligencia (#1081)
- **109** · El chat en vivo funciona con el rol real de la base (#1084)
- **110** · Un aviso de pago rechazado no acredita (#1090)
- **113** · Los topes de gasto de los anuncios se cumplen (#998)
- **115** · El extracto, la retención y el cierre de billetera funcionan con el rol real de la base y con sus frenos (#1091)
- **118** · Un producto aprobado que se corrige puede volver a revisarse y no queda sin venta (#1101)
- **119** · Los topes diario y mensual se aplican a todas las salidas de dinero (#1095)
- **124** · Un oyente nuevo no se saltea lo publicado antes de su primer arranque (#1102)
- **131** · Endurecimiento de funciones y roles de la base, con verificación en la prueba de humo del esquema (#1116, dentro de #1152)
- **145** · El simulador de costos de `/tarifas`, en la web pública, muestra el costo real (#1122)
- **135** · Un movimiento no se devuelve más de una vez ni por más de su importe, y lo ya excedido queda a la vista de una persona (#1159)
- **158** · Identidad tiene topes de correo propios (#1163, dentro de #1173)
- **162** · `notificaciones` puede leer el aviso cuando se apagan los pagos automáticos (#1114)
- **171** · `identidad` tiene margen de memoria y de conexiones para los ingresos simultáneos (#1143)
- **165** · Nadie queda con la identidad aprobada y la cuenta trabada (#1140)
- **172** · Una cuota no figura pagada si su plata ya volvió (#1159)
- **178** · Deshacer el reverso de una cuota deja iguales el libro y la cuota (#1161, R5)
- **185** · Disolver un grupo, reemplazar a un integrante y traspasar un cupo quedan apagados con sus propios interruptores, y un intento se rechaza después de instalar (#1155, dentro de #1173; T2 la comprobó en ejecución sobre 4452dfc2a)
- **183** · Un servicio que falla da un mensaje propio y 503, también en los registros (#1157, R3)
- **133** · Un retiro de negocio autorizado y sin despachar se ve en Tesorería con su antigüedad (TEST); se despacha solo, con las mismas reglas que el de personas (PRODUCCIÓN) (#1129, dentro de #1152)
- **136** · Garantía restringe por mora con los permisos reales: consulta de sí o no sobre reclamos abiertos, con permiso propio y rastro (#1120)
- **152** · Varios envíos a la vez del mismo retiro de negocio no se traban entre sí (#1113) (#1113)
- **159** · Al transferir se distingue a dos compañeros con el mismo nombre antes de confirmar (#1153; elegir de una lista (#1138) queda para después de TEST)
- **164** · Los eventos de una misma tanda se publican en el orden en que se escribieron (#1130)
- **176** · En las listas del backoffice, abrir una ficha justo después de buscar siempre funciona (#1145, dentro de #1173; R6 cumplida en f1bf21630, con respuestas simuladas)
- **198** · La persona titular consulta, responde y apela una medida sobre su propia cuenta, probado con su rol real de base (934cf308f, dentro de #1173)
- **227** · Pagar la cuota con saldo funciona aunque la persona esté en muchos grupos (arreglo de Pablo en #1183) (#1184, y en `test` con #1183)

## 2. Aprobada, esperando CI y fusión

- **1** · Segunda confirmación completa en `dev` (#1033, y la cuota: E17 `-h7` con la app `-h4` de E2 en un mismo PR)
- **8** · #976 y el libro de asientos de E11 juntos (#1076 en 4711bc003, R5 y R2; última unión, dentro de #1168)
- **18** · Sellado de grupos nuevos (#995 en 1a78aa9d5, R4)
- **28** · La comisión devengada entra al mayor (#1177: R5, R6 y R7 en 7f590752d; la punta que entra es 578fd82f1, con las pantallas de E14 y la 217: faltan sus vistos)
- **30** · `CONSUMO_DE_SOCIOS_HABILITADO` encendido (#1177: R5, R6 y R7 en 7f590752d; la punta que entra es 578fd82f1, con las pantallas de E14 y la 217: faltan sus vistos)
- **32** · A `test` no llega #989 sin el PR chico de E14 (#1013) (#1074, que incluye #1013)
- **36** · Alarma por operación sin asiento (dentro de la 8)
- **38** · Una devolución de cuota pagada por QR no puede figurar hecha sin mover la plata (#1174 y E5 en d430fcbb1: R5, R1 y R7, y T2 en ejecución; vistos por mensaje; última unión, donde T2 la repite en corto; falta mirar en la app cómo se ven los dos avisos)
- **45** · Un reverso que dejaría a alguien en negativo queda pendiente y visible en Tesorería (dentro de la 8)
- **46** · Alarma si no queda ningún superusuario a quien avisar (dentro de la 8)
- **48** · Dar de alta a personal con permisos críticos pide una segunda persona (#1175 en 6fff11535: R4 y R6; dentro de la 9)
- **53** · Si se deshace el pago de una compra, el negocio deja de verla cobrada (#1178 en 9acea03e6: R1, R2 y R7; dentro de la 9)
- **54** · Si `tarifas` se corta al cotizar, el cobro al negocio se retoma solo (#1178 en 9acea03e6: R1, R2 y R7; dentro de la 9)
- **56** · Quien aprueba sumar un permiso a un rol ve quiénes lo reciben, y si la lista cambió se vuelve a pedir (#1175 en 6fff11535: R4 y R6; dentro de la 9)
- **58** · Una dependencia caída no hace que Kong deje afuera a un servicio entero (#995, 1a78aa9d5: R4 cumplida, ejecutada; dentro de la 9 (c801b368c) como f0d2fa3be)
- **78** · Cada rol sembrado puede terminar las tareas de su cargo en el backoffice, y no hay tarea que ningún rol pueda terminar (#1175 en 6fff11535: R4 y R6; dentro de la 9)
- **88** · Una operación que cruza un umbral acumulado se completa y queda registrada para evaluar (E18 en 99ea7709f: R1, R4 y R6; visto por mensaje a F1; dentro de la 9)
- **93** · Acreditar y conciliar piden permisos distintos (#1175 en 6fff11535: R4 y R6; dentro de la 9)
- **94** · Un presupuesto lo aprueba otra persona (#1177: R5, R6 y R7 en 7f590752d; la punta que entra es 578fd82f1, con las pantallas de E14 y la 217: faltan sus vistos)
- **97** · Un pago al negocio que quedó a mitad se retoma solo cuando `tarifas` vuelve (#1178 en 9acea03e6: R1, R2 y R7; dentro de la 9)
- **104** · La liquidación de publicidad cubre solo meses terminados, y todo consumo queda facturado o pendiente (#1177: R5, R6 y R7 en 7f590752d; la punta que entra es 578fd82f1, con las pantallas de E14 y la 217: faltan sus vistos)
- **105** · Un reverso no lo pide ni lo autoriza quien participa en la operación (#1174 en c8a576eb2, R5, R7 y R3; última unión)
- **121-A** · Los cobros y pagos del ERP emiten su aviso y se muestran «sin asentar» (#1177: R5, R6 y R7 en 7f590752d; la punta que entra es 578fd82f1, con las pantallas de E14 y la 217: faltan sus vistos)
- **126** · Moderar aprueba la versión leída: si el contenido cambió, se rechaza y se vuelve a mostrar (#1109, R5; dentro de la 8)
- **132** · La reversa directa de una compra entregada se rechaza salvo que nazca de un reclamo resuelto; la de un pago con QR queda apagada, por omisión (#1174 en c8a576eb2, R5, R7 y R3; última unión)
- **173** · Las alarmas las recibe una persona por la campana y por correo, y se avisa si el evaluador deja de correr (#1164 en d543fd64a, R3 y R4; la 8 la trae)
- **194** · Tope único de duración en el servidor para cada salida de dinero (TEST); consultar y cerrar una operación por su clave, con respuesta exacta (PRODUCCIÓN) (#1170 en c7c480e1c: R7; visto por mensaje a F1; dentro de la 9)
- **203** · Toda recarga cobrada por el proveedor termina acreditada una sola vez o visible para Tesorería con alarma y aviso, también si se confirma tarde (#1107), con un control que compara lo cobrado por el proveedor con lo acreditado o en revisión (#1186 en 32b835128: R1 y R7, y T2 en ejecución; vistos por mensaje; última unión)
- **210** · El detalle de un integrante del grupo responde en la app, respetando quién puede ver el contacto y con qué consentimiento; un control impide lecturas sin transacción en todos los servicios (#1179 en 67534df86: R4 el servidor, R2 la app; dentro de la 9 (c801b368c))
- **214** · Cumplimiento resuelve una apelación desde el backoffice, con otra persona, y quien apeló ve el resultado en la app; probado con servicios reales (E16 en 17fee4237: R4 el servidor, R2 la pantalla; vistos por mensaje; última unión)
- **217** · Un hecho contable que queda en espera o es rechazado avisa con una alarma a una persona, no solo en el registro (dentro de 578fd82f1 (ERP): R5, por mensaje de F1; última unión)
- **219** · Los reembolsos de cuota cumplen la misma separación de personas que los reversos y las comisiones (6f9a3f239, R5, a falta de CI; visto por mensaje de la orquestadora. Va dentro de d430fcbb1 (la 38), aprobada por R5, R1 y R7; última unión)
- **229** · Producción no arranca con el registro contable apagado (#1032) (#1032 en bdf2e2d70, R4; última unión)
- **244** · «Tus dispositivos» en la app, en su forma mínima, con el camino a cambiar la contraseña (E4 en f69440212: R2; visto por mensaje de F1; última unión)
- **250** · Los plazos de una compra se cumplen solos, probado con el reloj adelantado (E1 en 59e8c56a6: R1 y R7, por mensaje de F1 y de E1; pide CI en verde y que en TEST quede encendido; T2 lleva 3 de 12 casos, los 3 bien; última unión)

## 3. Todavía sin aprobar

**En revisión** (con PR o rama lista, o aprobado solo en parte):

- **7** · #977 con sucursal validada y alta de proveedor completa (#977 ya en `dev`; falta confirmar el alta de proveedor completa)
- **116** · Los documentos de identidad los abre solo Cumplimiento (la de E13, #1175, aprobada; la de E7 (fdc8a8828), sin subir: espera el permiso del usuario)
- **120** · Solo quien atiende hoy un negocio lee sus chats; al perder el acceso deja de leerlos en segundos, y cada negocio ve solo los suyos (E7 (b9f1ae2f5), la revisa R4)
- **181** · Un reintento de una salida de dinero devuelve el resultado de la primera, aunque otro servicio no responda o se haya cerrado la app (#1160, #1169 y #1151 en `dev`, con los vistos de R4; falta la app de E2 `-h4`)
- **202** · Decisión del usuario del 2026-12-25 («Visuales antes de TEST»): la tanda visual está en dev, con pantallas miradas en 360/412/768, claro y oscuro, sin P0 ni P1 de aspecto o ergonomía (V1 publicada; E2 a medias y E10 escrita, las dos sin subir)
- **204** · Pasos previos del pase, con freno si fallan: topics de Kafka declarados creados antes de arrancar, cuentas de servicio resincronizadas y autenticando, eventos sin publicar bajando a cero, y el evaluador de alarmas programado y probado con una alarma real (los frenos ya están en la guía; falta #1164 y repetirlo en el ensayo final)
- **209** · El borde distingue un servicio caído de una respuesta de error puntual, y un archivo inexistente se contesta como tal; probado con servicios reales (falta un segundo arreglo de T1, después de #1182)
- **215** · La campana de la app muestra los avisos de la persona, los conserva al cerrar y cuenta bien los no leídos (E8 y V1; revisa R2)
- **216** · Un control contra listas simuladas se muestra como simulado en el alta y en Cumplimiento, y producción no arranca con ellas (E7; revisan R4 y R2)
- **218** · Lo que ve un usuario del negocio en la analítica respeta las sucursales que tiene asignadas (E7; revisa R4)
- **225** · El detalle de un grupo iniciado dice «En curso» y los indicadores lo cuentan (servidor de E11 en 7bf800bba; la pantalla de E2 (0d7ca0e32), sin subir)
- **228** · La pantalla de saldo no hace una llamada por grupo (E1 en #1192 (08e2a4599); revisa R1)
- **234** · Simular recargas y retiros se ve en la web y en el menú de TEST, y no existe en producción (#1014 y #1023) (#1014 en a0e97c1e3, aprobado por R1; #1023 en f02c0632d, unido con c801b368c; revisan R1, R3 y R4)
- **238** · El cierre diario se completa cada día y hay extractos (E15 en b09415008; revisan R7 y R1, y E4 repite)
- **239** · «Cambiar contraseña» funciona en la app, de punta a punta (E4, con un ajuste de pantalla en curso; revisan R2 y R6)
- **243** · La declaración de «Verificación adicional» se envía y la pantalla dice cómo quedó (E4, con un ajuste de pantalla en curso; revisan R2 y R4)
- **245** · La pantalla de una recarga sin QR muestra cómo terminó (E2; revisa R1)
- **258** · El cambio de contraseña, del lado del servidor; entra junto con la 239 (E17 en 9c383692c; revisan R5 y R4; va con la 239)
- **261** · Efectos de un descargo aceptado, comprobados en ejecución (E6 en 903dd75ce; revisan R1 y R7, y T2)
- **262** · Las fotos y los audios del chat se ven, y solo los ve quien está en la conversación (E5, desde la -h2; revisan R3 y R4; T2 la prueba)
- **269** · Pantallas de salir del grupo y ver mi reparto, y la bandeja de Contabilidad (E11, desde la -h15 (dfd552f66); revisan R1 y R2)
- **270** · El asiento de una transferencia entre personas, comprobado en ejecución (E15; frena TEST. Faltan el arreglo, los vistos y sus dos piezas para la guía)
- **275** · Comparación de todas las ramas contra lo que entra, repetida sobre la última unión (D1; falta sobre la última unión armada)
- **276** · Al quitar un acceso o un permiso, quien lo tenía deja de usarlo enseguida (E13, desde la -h32; revisan R5 y R4)
- **277** · El negocio ve y contesta los mensajes de sus clientes en su bandeja (E7, con E3; revisa R2 y prueba T2)
- **279** · Tesorería abre la pantalla de pagos a proveedores y paga; Contabilidad registra; nadie paga lo que registró (E14; revisan R6 y R1)
- **280** · SUPER_ADMIN no pierde ningún permiso frente a dev, incluida la lectura del libro, hasta que el usuario lo decida (E11, solo la lectura del libro de asientos; revisan R4 y R5)
- **284** · Reintentar una operación de dinero desde la app es siempre la misma operación (E2, sin subir; revisa R1 y la ejecuta E4)
- **285** · Las fotos y audios que ve otra persona se entregan sin los datos que agrega el teléfono (E5, con E3; revisa R4)
- **286** · Una transferencia igual a una reciente pide confirmar, como el retiro (corrida chica) (E1 y E2; revisan R1 y R7; corrida chica)

**Espera al usuario**: un permiso en el chat de esa sesión para subir la rama, o una decisión:

- **63** · La persona puede leer sus avisos dentro de la app (E8 `-h5`)
- **65** · Registrar o cambiar la cuenta destino de una persona pide código (E2 `-h7`; el servidor es #1073, aprobado)
- **111** · Las fotos se guardan sin metadatos (E9, rama de fotos sin subir; el commit va a cambiar)
- **127** · Subir archivos comprueba permiso y peso antes de leer, y mantiene acotada la memoria (E9, `local/e9-subidas`)
- **205** · #1160 no llega a TEST sin la app que maneja AP-CU11-25 (segundo retiro igual con el primero en camino) (E2 `-h4` (7472fa57b), escrita sin subir; E8 la repite contra los servicios reales)
- **208** · La persona registra su cuenta bancaria desde la app con la segunda confirmación que pide el servidor, y cada rechazo de cargar, registrar y retirar explica el motivo; probado en la app contra los servicios reales (E2 `-h7` (adcabfbd0), escrita sin subir; E8 la repite contra los servicios reales)

**En trabajo** (no encontré su PR; le pregunté a cada dueña):

- **224** · Tocar un aviso y «Ver mis grupos» llevan siempre a la pantalla que corresponde (va con la 215)

## 4. Se cierran en el servidor o en la pasada final

- **2** · Los dos interruptores de E1 encendidos en TEST (cargar las dos variables)
- **3** · Recorrido conjunto de T2 sin P0 ni P1 (recorrido de T2)
- **19** · `CONSUMO_DE_ASIENTOS_HABILITADO` no apagado (mirar la variable)
- **22** · Pasada final de cada flujo en tres escenarios, sin P0 ni P1 (pasada final de A1 y T2)
- **23** · Portal del proveedor creado en Coolify, con dominio (crear el portal en Coolify)
- **27** · Representantes de negocio activos sin rol (asignar los roles)
- **41** · El dueño del esquema tiene `BYPASSRLS` o es superusuario (mirar el permiso)
- **59** · Transferir y comprar exigen segundo factor en TEST (cargar las dos variables)
- **70** · En TEST nadie suspende cuentas, salvo una persona de prueba, y ninguna suspensión ocurre sola (E17 confirmó en el código que ninguna suspensión ocurre sola; la guía cuenta suspendidos y quién tiene el rol)
- **99** · Corrida de CI completa y lanzada a mano, sin controles salteados, sobre el commit exacto que pasa (lanzar la corrida completa)
- **144** · Todos los canales de mensajes y sus colas de error existen antes de levantar los servicios (crear y comparar los canales, paso 5-B)
- **179** · Ninguna cuota figura pagada sin su cobro en el libro, y las inversiones con el aliado y los retiros de negocios siguen apagados (correr las comprobaciones de los pasos 1-D, 3, 7 y 8)
- **206** · Los retiros de negocios quedan apagados en todos los ambientes hasta que tengan el mismo control de repetición que los de una persona, en portal y servidor, con el visto de R7 (comprobar que estén apagados, paso 7)
