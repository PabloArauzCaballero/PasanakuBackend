# Qué quedó afuera de `dev`

Pedido de la orquestadora, 25/12 23:24 UTC. Compara las 416 ramas de esta tanda con #1189 (1c25e8e20) más las 23 puntas publicadas de la última unión y de la visual. Sale de `ensayo/que-quedo-afuera.py`; los commits, uno por uno, están en `evidencia/ramas-con-algo-afuera.txt`.

**Cómo se hizo.** Commit por commit: primero por ancestro; después por archivo idéntico en cualquier momento de la historia de la unión; y lo que quedaba, línea por línea contra todos los archivos de la unión. Quedan sin contar documentos, capturas y lo que se genera solo. Encuentra el caso de T2 (c481a129b) sin buscarlo. De 1.010 commits fuera por ancestro, 579 son solo documentos y 376 tienen algo que no está. Están en 115 ramas.

| Clase | Ramas |
|---|---|
| Olvido: terminado o casi, y nadie lo sumó ni lo anotó | 7 |
| Para confirmar con su dueña | 13 |
| A propósito, para después | 78 |
| Reemplazado | 17 |

**Lo clasifiqué yo**, cruzando condiciones, PR, reportes y mensajes. «A propósito» quiere decir que hay una condición o una decisión escrita, no que la dueña lo haya confirmado hoy.

## 1. Olvidos

| Rama y commit | Qué hace | ¿La app o las webs ya dependen? | Por qué quedó afuera, y qué hacer |
|---|---|---|---|
| `e5-soporte-h2` 3661b499f | Fotos y audios del chat (c481a129b); aviso «te respondieron» y de ticket vencido; la operación adjunta se comprueba con su dueña; «Mis reclamos» en la app | **SÍ, la app:** pide `/conversaciones/{id}/adjuntos/{id}/contenido`, que ningún contrato declara. Del resto, no | Es la segunda parte de Soporte, terminada y probada (53 de 55). A `dev` entró solo la primera, #983. La foto es la 262, de TEST. **Recomiendo TEST también para los avisos:** hoy Soporte contesta y la persona no se entera |
| `e11-libro-asientos-h15` 23e5f186f | App: por qué no se puede salir del grupo, cuánto se devolvería y cuánto toca al terminar. Backoffice: repartos y cierres de grupo por revisar | **Al revés:** el servidor ya está en `dev` (#1159) y nadie lo llama: `/grupos/mis-retiros`, `/grupos/{id}/retiros/previa`, `/billetera/repartos`, `/contabilidad/repartos` y `/contabilidad/cierres-de-grupos` | 14 de 15, contra dobles. En la lista de la última unión figuró «E11 -h15» con un commit que era de E15: puede haberse perdido ahí. **Recomiendo TEST:** sin esto, Contabilidad no ve los repartos que esperan |
| `e11-libro-asientos-h5` 1d0483716 | La transferencia entre personas nace con su asiento | No | Lo pidió A1 a las 05:12. E11 se lo pasó a E15 (fila siguiente) y no llegó a un PR |
| `e15-contabilidad-extracto-h5` 4175783d8 | Lo mismo, integrado por E15 (R-CTB-19) | No | Sin PR. Que E15 diga si el libro lo necesita o lo cubre otra cosa. Yo no encontré un reemplazo: `CU12TransferirSaldo` no menciona el asiento |
| `e5-soporte-h6` a1ea20cb0 | Encuesta al cerrar un ticket y respuestas guardadas del equipo | No | Lo pidió A1 a las 05:12. Sin PR ni condición. No veo que TEST lo necesite: después, con número |
| `e15-contabilidad-extracto-h16` 31273f079 | El preaviso de una tarifa nueva corre desde que consta el aviso a la gente | No | Sin PR ni condición. Es de cumplimiento de plazos: ponerle número, de PRODUCCIÓN |
| `e17-acceso-personas-h2` 883fdeaa9 | Recuperar la cuenta con ayuda, revisión de identidad y dos personas | No | Unas 3.000 líneas, app incluida, sin PR ni condición. Decidir: número de PRODUCCIÓN, o descartarla |

## 2. Rutas que se llaman y no existen

Las rutas que piden la app, el backoffice, la web y el portal, contra los contratos de los 17 servicios en 1c25e8e20 y en las 23 puntas.

| Quién | Ruta | Qué pasa |
|---|---|---|
| **App** | `GET /conversaciones/{id}/adjuntos/{id}/contenido` | No existe: las fotos y los audios del chat no se ven. Condición 262 |
| `notificaciones` | `GET /grupos/{id}/destinatarios-de-avisos` | El código dice «endpoint faltante». Es para los recordatorios de cuotas, y está apagado (`NOTIFICACIONES_CONSULTAS_HABILITADO` en `false`). **No encenderlo** hasta que `grupos` la tenga |
| Backoffice, web y portal | Ninguna | 228 rutas; las 2 que marca el control son del ERP, se arman con una variable, y existen |

La app no tenía este control: `ensayo/rutas-app.py` revisa 72 llamadas. **El CI corre el de las webs solo para el portal.** Conviene sumar los tres; no lo toqué.

**Al revés, servidor sin pantalla:** además de las cinco rutas de E11 `-h15`, `GET /publicidad/compras/trabadas` no la llama nadie. Que E3 diga quién la usa.

## 3. Para confirmar

| Rama y commit | Qué hace | ¿La app o las webs ya dependen? | Por qué quedó afuera, y qué hacer |
|---|---|---|---|
| `e13-roles-segregacion-h32` 6dba41eb8 | Quitar un acceso o un permiso cierra siempre las sesiones | No | Hecha a la vez que #1175, que no la trae entera. Que E13 diga si va con TEST |
| `e13-roles-segregacion-h14` 6fa88d77b | Marketing crea las campañas y su jefatura las aprueba | No | Sin PR. E13 y E8 |
| `e13-roles-segregacion-h25` 593a0fb7a | El catálogo dice lo que ningún cargo debe tener, y una prueba lo vigila | No | Sin PR. E13; puede ser parte de la 259 |
| `e14-borrador-factura` 5bcc7f6cf | Lo escrito de una factura no se pierde al cerrar el formulario | No | Sin PR. E14 |
| `e14-ficha-y-aviso` 2eb922517 | El aviso de un estado financiero dice si es provisorio; cuenta documentos revertidos a mano | No | Lo que falta son sobre todo esquemas de eventos. E14 |
| `e11-libro-asientos-h22` d904f5795 | Los importes de Cumplimiento se leen con el formato común | No | Ocho líneas, sin PR. E11 |
| `e12-autenticador-h18` 8c181e483 | Avisos de resoluciones | No | Marcada como en curso. E12 |
| `e6-observabilidad-proveedores-h20` f99dec1c0 | Tres alarmas: almacén de archivos, documentos sin asiento, control del ERP (#1112) | No | PR abierto, sin número. **Mirarla para TEST:** la 217 cubre solo parte |
| `e1-dinero-servidor-h47` 415858666 | El rechazo por límite dice cuánto se puede todavía (#1180) | No | PR abierto, sin número |
| `e5-soporte-h5` 7466e00e1 | Simular recargas y retiros desde el menú (#1023) | No | Es la 234, de TEST. E5 la rehace: que no se pierda |
| `v1-visual-app` 3e5991fe2 | Accesos que no se corren y letra grande (8761c5b5f) | No | Commit posterior a dfc28e5fe, el que está en la lista visual. Sumarlo |
| `e13-aviso-superusuarios-h3` cb2906999 | La prueba de una alarma reservada se dice prueba | No | Es de las 23:18. E13 |
| `t1-permisos-reales-h21` 566c93736 | Volver a asentar hechos que Kafka ya no guarda (#1172) | No | T1 prepara la variante para TEST |

## 4. A propósito, para después

| Rama y commit | Qué hace | ¿La app o las webs ya dependen? | Por qué quedó afuera, y qué hacer |
|---|---|---|---|
| `e6-observabilidad-proveedores-h11` a2be7959c | El modelo A no se puede encender incompleto (#1044) | No | Fuera de TEST por decisión (F1). El modelo A está apagado |
| `e6-observabilidad-proveedores-h13` 1ceb580fd | El banco devuelve una entrega ya confirmada (#1064) | No | 69 y 233 |
| `e11-libro-asientos-h11` 59dcdde74 | El banco devuelve un pago: corrige el turno (#1078) | No | 69 y 233 |
| `e6-observabilidad-proveedores-h2` c7421e302 | Cambiar el proveedor de mensajería (#986) | La pantalla está, apagada, y lo dice | Después de TEST (F1) |
| `e6-observabilidad-proveedores-h21` 9dd5dbf7e | El aviso de la pasarela apura la recarga (#1119) | No | 123 |
| `e6-observabilidad-proveedores-h30` af463d54b | Expediente por mora solo a quien debe (#1188) | No | 240 |
| `e16-mora-sin-vencer` be3a8bc5d | Garantía comprueba el vencimiento | No | 230 |
| `e5-soporte-h3` a9bbd12e1 | Reclamo de entrega de un negocio | No | 254 |
| `e4-app-marketplace-h3` fcad76183 | Quien compró ve el reclamo del comercio y contesta | No | 254 |
| `e11-libro-asientos-h3` 3781283ae | Con un reclamo de entrega abierto, la plata no vence sola | No | 254. **Tenerla en cuenta en la 250**, que libera compras vencidas |
| `e5-soporte-h9` 8f0019568 | Cola de cuentas destino por verificar (#1086) | No | Fuera de TEST por decisión (F1) |
| `e5-soporte-h11` 76660d279 | Si KYC no contesta, no se dice que el titular no coincide | No | 182 |
| `e5-soporte-h18` 967d2e099 | Un reclamo se cierra a favor solo con su devolución | No | 184 |
| `e4-app-marketplace-h6` bde2fc8b5 | Pantalla de una cuenta suspendida | No | 241 |
| `e17-acceso-personas-h23` 4ba828d9b | Suspendida, ve sus cuotas y confirma ese pago | No | 241. Entra a TEST si llega con vistos |
| `e1-dinero-servidor-h21` 2c81fc2c2 | Suspendida, ve y paga su cuota | No | 241 |
| `e4-app-marketplace-h9` d69597056 | El tope del recargo dice su moneda (#1137) | No | 156 |
| `e4-app-marketplace-h14` 49d2a8dde | «Tu turno está en proceso» | No | 192 |
| `e1-dinero-servidor-h13` 46b9cfc38 | Pago automático de la cuota (#1061) | No | Apagado en TEST |
| `e17-acceso-personas-h19` 128b81459 | Grupos dice a quién cobrarle la cuota automática | No | Va con el pago automático |
| `e1-dinero-servidor-h18` 234edec10 | Una operación sin tarifa se rechaza (#1121) | No | 98 |
| `e1-dinero-servidor-h36` 3d6f59c93 | Control previo de tarifas (#1134) | No | 98 |
| `e1-dinero-servidor-h37` 89b8fde62 | Un tarifario incompleto no entra en vigencia (#1148) | No | 98 |
| `e1-dinero-servidor-h26` 88d6be46d | De un negocio frenado no sale plata (#1118) | No | 196 |
| `e1-dinero-servidor-h27` dd8909b50 | Los retiros de negocios se despachan (#1125) | No | 133 y 188 |
| `e1-dinero-servidor-h46` 9f37d2b44 | A qué hora salió cada retiro (#1185) | No | Apoya la 196 |
| `e1-dinero-servidor-h28` 280681829 | Costos sin tener cuenta (#1131) | No | 146 |
| `e1-dinero-servidor-h32` 4f4790230 | Transferir: elegir entre dos con el mismo nombre (#1138) | No | 159: para TEST alcanza #1153 |
| `e1-dinero-servidor-h33` 352abb443 | Método del IVA con fecha (#1139) | No | 155 |
| `e1-dinero-servidor-h35` ffd79d037 | Porcentajes imposibles (#1158) | No | 147. La guía lo comprueba con una consulta |
| `e1-dinero-servidor-h38` f019cf23a | Un solo contrato para pagar por un banco (#1181) | No | 175 |
| `e1-dinero-servidor-h49` 324114d25 | Prueba del corte de 20 segundos (#1187) | No | Solo prueba, de la 194 |
| `e11-libro-asientos-h16` b6313e3a0 | Inversiones: sin cobro no se confirma | No | 150 y 260. Inversiones, apagadas |
| `e11-libro-asientos-h18` f3589b65f | El aviso de un reverso dice quién lo pidió | No | 201 |
| `e11-libro-asientos-h19` 7b01e63e3 | Repetir una cuota pagada no depende de grupos | No | 182 |
| `e11-libro-asientos-h20` 43250719c | Reembolsos y reversos a la vista de Contabilidad | No | 180 |
| `e12-autenticador-h20` 7296e26ce | Aviso a los afectados por un incidente | No | 137 |
| `e12-autenticador-h22` b9cf401a1 | A quien le toca cobrar y no tiene cuenta se le avisa | No | 170, a TEST solo si llega |
| `e12-autenticador-h23` a615e5528 | Avisos de compra en confirmación y de reembolso cerrado | No | 197 |
| `e12-autenticador-h26` 78ca08d34 | «No contestó» no es «hay un reclamo» | No | 182 |
| `e12-autenticador-h28` 041093b81 | Una votación la cancela solo quien la propuso | No | 195 |
| `e13-roles-segregacion-h15` 1b10c18fd | Tarifario y reglas automáticas, entre dos personas | No | 95 |
| `e13-roles-segregacion-h19` 18b1c09a4 | Quien no ve el documento no decide una identidad | No | Preparada: espera una decisión |
| `e13-roles-segregacion-h26` 75d0bf872 | A un proveedor de pago lo activa otra persona | No | 114 |
| `e13-roles-segregacion-h33` 7d98c8e87 | La siembra puede encender un proveedor | No | Va con la anterior |
| `e13-roles-segregacion-h27` 8971ec12d | Inversiones: devengar a mano, entre dos personas | No | 114 |
| `e13-roles-segregacion-h28` ba9946974 | Al administrador de un grupo lo cambian dos personas | No | 114 |
| `e13-roles-segregacion-h29` d1f1be72b | Generar cuotas a mano pide un motivo | No | 114 |
| `e13-roles-segregacion-h30` d40b47eb7 | Quien aprueba ve lo que espera y puede rechazarlo | No | 114 |
| `e13-roles-segregacion-h31` 243671f1e | Una sola bandeja para la segunda persona | No | 114 |
| `e14-archivo-de-factura` 850a772c6 | El archivo de la factura se sube y se guarda | No | 189 |
| `e14-dato-equivocado` e2a4d11dd | Un pago con un dato equivocado se corrige | No | 193 |
| `e14-despues-de-test` 485c168fe | Una factura anulada no sale en «Al día» | No | El nombre de la rama lo dice: después de TEST |
| `e14-firma-extra` 296fdb6a7 | Segunda aprobación de compras grandes | No | 163 |
| `e14-iva-declarado` 32f678e4c | Se guarda el IVA de la factura | No | 155 |
| `e15-contabilidad-extracto-h17` 65a8076e6 | Control contable diario | No | 68 |
| `e15-contabilidad-extracto-h19` c9deba306 | Reembolso que queda por devolver | No | 201 |
| `e15-contabilidad-extracto-h7` ba6b2f68d | La cuota por QR devuelta vuelve al saldo | No | 201. El destino espera al usuario. La guía usa una consulta de esta rama |
| `e17-acceso-personas-h9` affa0fdbe | La persona lee su medida; desde cuándo queda avisada | No | 157 y 199 |
| `e17-acceso-personas-h20` 0b1ab8704 | Tope de correos por red al entrar y al recuperar | No | En curso; amplía la 158, que ya está en `dev` |
| `e18-cotizacion-diaria` fa39aa18b | Cotización del dólar, vigente y con dos personas | No | 102 |
| `e18-cribado-personas` 2db18f79d | Control de listas a personas | No | 125, 142 y 148 |
| `e18-saldo-maximo` ca7741290 | Saldo máximo por nivel | No | 92 |
| `e9-motor-links` 7dc4439ea | Enlaces cortos con QR (#985) | No | Fuera de TEST por decisión (F1) |
| `t1-permisos-reales-h12` d2366e328 | Consulta de baja de avisos (#1117) | No | 138 |
| `t1-permisos-reales-h18` 5a5d9f6cb | Cada esquema de evento dice lo que se publica (#1147) | No | 161 |
| `t1-permisos-reales-h19` 96d577833 | El logro del grupo espera el descargo (#1150) | No | 167 |
| `t1-permisos-reales-h20` 931477506 | Los avisos de un caso salen en orden (#1154) | No | 166 |
| `t1-permisos-reales-h8` 488db33e0 | Pruebas con el rol real (#1110) | No | Solo pruebas |
| `t1-permisos-reales-h11` 7557d5ce2 | Una prueba espera los nombres (#1115) | No | Solo pruebas |
| `d1-pases-h10` d75a4aebe | Grafana con ingreso (#1030) | No | Fuera de TEST por decisión (F1) |
| `d1-pases-h14` 26e3d3d8d | Pruebas de navegador en el CI (#1050) | No | Fuera de TEST por decisión (F1) |
| `d1-pases-h18` df0d3f31c | Una cuenta del almacén por servicio (#1100) | No | 117 y 189 |
| `d1-pases-h26` f6dcf8342 | La del ERP | No | 189 |
| `d1-pases-h21` 4f19629f4 | La base limita quién libera una retención | No | 130 |
| `d1-pases-h6` ca7e6fe3c | Kafka actualizado | No | 37 |
| `pablo/tercera-cuenta-prueba` ea7e68b9e | Tercera cuenta de prueba (#1011) | No | PR abierto de Pablo: lo decide él |
| `promocion-dev-a-main` 576a385be | Actualizaciones de dependencias viejas (#972) | No | Son anteriores a esta tanda |

## 5. Reemplazado

| Rama y commit | Qué hace | ¿La app o las webs ya dependen? | Por qué quedó afuera, y qué hacer |
|---|---|---|---|
| `e7-kyp-proveedores` 858945b3f | Alta de negocios, listas simuladas, freno, documentos, reemplazo | No | La reemplazan las puntas locales de E7 (dc742fa6e, 0d481c6e3, dc28cc37d), que esperan el permiso del usuario. Lo del reemplazo es la 64-B y la 237; lo del freno, la 190 y la 196. **Que E7 confirme que sus puntas traen el resto** |
| `e11-libro-asientos-h6` 6b51fcf15 | Bandeja de retiros | No | La unión tiene otra pantalla de retiros pendientes |
| `e11-libro-asientos-h2` ccb192f86 | El rescate devuelve capital propio (#1004, cerrado) | No | Quedó una versión posterior |
| `e6-observabilidad-proveedores-h14` 7461e0070 | Todo pago por QR confirmado queda registrado (#1079) | No | Dentro de #1186 |
| `e6-observabilidad-proveedores-h18` 770257298 | Recarga pagada tarde (#1107) | No | Dentro de #1186 |
| `e6-observabilidad-proveedores-h7` cd3e9bde5 | No abrir expediente a quien pagó (#1019) | No | Por #1188 |
| `e1-dinero-servidor-h15` b45d09093 | Cuenta de cobro con segundo factor | No | Por #1073; faltan ocho líneas |
| `e1-dinero-servidor-h39` 6bff193be | Transferir por nombre a una sola persona (#1146, cerrado) | No | Por #1153 |
| `e12-autenticador` f1b6ce609 | Autenticador del backoffice (#988, cerrado) | No | Por versiones posteriores |
| `e2-app-dinero` a76ddac72 | Cargar, pagar y retirar (#980, cerrado) | No | Por versiones posteriores |
| `e13-roles-segregacion-h24` 5fa6c8347 | Una línea de una prueba | No | Sin efecto |
| `e14-erp-comercial` b3e2831ea | Moneda, tope y dos personas en la compra | No | Por #1177 |
| `e15-contabilidad-extracto` 62235b457 | Matriz de cobertura contable | No | Por versiones posteriores |
| `e17-acceso-personas-h11` 919fa478d | A quién cobrarle la cuota automática | No | Por la -h19 |
| `e17-acceso-personas-h21` cbf102c43 | Una prueba que no se cruza | No | Una línea |
| `t2-integracion` 51f88aef9 | Uniones provisorias de T2 | No | Eran para probar |
| `pablo/prueba-cu10-aislada` 98aa4164d | Una prueba aislada (#1015, cerrado) | No | Una línea |

## No cubierto

- **Lo que está solo en el contenedor de E2, E7, E8, E9 y E10**, sin subir: no lo puedo ver.
- La mezcla de las 23 puntas todavía no existe: comparé contra cada una, no contra el resultado. Un choque mal resuelto puede perder algo. **Repetir esto sobre la última unión ya armada.**
- Una línea igual en otro archivo cuenta como presente, y una reescrita cuenta como ausente. Un commit al que le faltan una o dos líneas, y tiene el resto, no se lista.
- Las rutas se comparan por dirección y método, no por campos, permisos ni eventos.
- No ejecuté nada: es lectura de código.
