"""QUE-QUEDO-AFUERA.md: clasifica cada rama de evidencia/ramas-con-algo-afuera.txt. Falla si una queda sin clasificar o sobra."""
import re, pathlib
D = pathlib.Path(__file__).resolve().parent.parent
G = {m[1]: (m[2], int(m[3])) for m in re.finditer(r'^## (\S+) \[(\w*)\] commits=\d+ lineas=(\d+)', (D / 'evidencia/ramas-con-algo-afuera.txt').read_text(), re.M)}
# clase | rama | que hace | dependen ya la app o las webs | por que y que hacer
T = '''
O | e5-soporte-20261225-h2 | Fotos y audios del chat (c481a129b); aviso «te respondieron» y de ticket vencido; la operación adjunta se comprueba con su dueña; «Mis reclamos» en la app | **SÍ, la app:** pide `/conversaciones/{id}/adjuntos/{id}/contenido`, que ningún contrato declara. Del resto, no | Es la segunda parte de Soporte, terminada y probada (53 de 55). A `dev` entró solo la primera, #983. La foto es la 262, de TEST. **Recomiendo TEST también para los avisos:** hoy Soporte contesta y la persona no se entera
O | e11-libro-asientos-20261225-h15 | App: por qué no se puede salir del grupo, cuánto se devolvería y cuánto toca al terminar. Backoffice: repartos y cierres de grupo por revisar | **Al revés:** el servidor ya está en `dev` (#1159) y nadie lo llama: `/grupos/mis-retiros`, `/grupos/{id}/retiros/previa`, `/billetera/repartos`, `/contabilidad/repartos` y `/contabilidad/cierres-de-grupos` | 14 de 15, contra dobles. En la lista de la última unión figuró «E11 -h15» con un commit que era de E15: puede haberse perdido ahí. **Recomiendo TEST:** sin esto, Contabilidad no ve los repartos que esperan
O | e11-libro-asientos-20261225-h5 | La transferencia entre personas nace con su asiento | No | Lo pidió A1 a las 05:12. E11 se lo pasó a E15 (fila siguiente) y no llegó a un PR
O | e15-contabilidad-extracto-20261225-h5 | Lo mismo, integrado por E15 (R-CTB-19) | No | Sin PR. Que E15 diga si el libro lo necesita o lo cubre otra cosa. Yo no encontré un reemplazo: `CU12TransferirSaldo` no menciona el asiento
O | e5-soporte-20261225-h6 | Encuesta al cerrar un ticket y respuestas guardadas del equipo | No | Lo pidió A1 a las 05:12. Sin PR ni condición. No veo que TEST lo necesite: después, con número
O | e15-contabilidad-extracto-20261225-h16 | El preaviso de una tarifa nueva corre desde que consta el aviso a la gente | No | Sin PR ni condición. Es de cumplimiento de plazos: ponerle número, de PRODUCCIÓN
O | e17-acceso-personas-20261225-h2 | Recuperar la cuenta con ayuda, revisión de identidad y dos personas | No | Unas 3.000 líneas, app incluida, sin PR ni condición. Decidir: número de PRODUCCIÓN, o descartarla
C | e13-roles-segregacion-20261225-h32 | Quitar un acceso o un permiso cierra siempre las sesiones | No | Hecha a la vez que #1175, que no la trae entera. Que E13 diga si va con TEST
C | e13-roles-segregacion-20261225-h14 | Marketing crea las campañas y su jefatura las aprueba | No | Sin PR. E13 y E8
C | e13-roles-segregacion-20261225-h25 | El catálogo dice lo que ningún cargo debe tener, y una prueba lo vigila | No | Sin PR. E13; puede ser parte de la 259
C | e14-borrador-factura-20261225 | Lo escrito de una factura no se pierde al cerrar el formulario | No | Sin PR. E14
C | e14-ficha-y-aviso-20261225 | El aviso de un estado financiero dice si es provisorio; cuenta documentos revertidos a mano | No | Lo que falta son sobre todo esquemas de eventos. E14
C | e11-libro-asientos-20261225-h22 | Los importes de Cumplimiento se leen con el formato común | No | Ocho líneas, sin PR. E11
C | e12-autenticador-20261225-h18 | Avisos de resoluciones | No | Marcada como en curso. E12
C | e6-observabilidad-proveedores-20261225-h20 | Tres alarmas: almacén de archivos, documentos sin asiento, control del ERP (#1112) | No | PR abierto, sin número. **Mirarla para TEST:** la 217 cubre solo parte
C | e1-dinero-servidor-20261225-h47 | El rechazo por límite dice cuánto se puede todavía (#1180) | No | PR abierto, sin número
C | e5-soporte-20261225-h5 | Simular recargas y retiros desde el menú (#1023) | No | Es la 234, de TEST. E5 la rehace: que no se pierda
C | v1-visual-app-20261225 | Accesos que no se corren y letra grande (8761c5b5f) | No | Commit posterior a dfc28e5fe, el que está en la lista visual. Sumarlo
C | e13-aviso-superusuarios-20261225-h3 | La prueba de una alarma reservada se dice prueba | No | Es de las 23:18. E13
C | t1-permisos-reales-20261225-h21 | Volver a asentar hechos que Kafka ya no guarda (#1172) | No | T1 prepara la variante para TEST
P | e6-observabilidad-proveedores-20261225-h11 | El modelo A no se puede encender incompleto (#1044) | No | Fuera de TEST por decisión (F1). El modelo A está apagado
P | e6-observabilidad-proveedores-20261225-h13 | El banco devuelve una entrega ya confirmada (#1064) | No | 69 y 233
P | e11-libro-asientos-20261225-h11 | El banco devuelve un pago: corrige el turno (#1078) | No | 69 y 233
P | e6-observabilidad-proveedores-20261225-h2 | Cambiar el proveedor de mensajería (#986) | La pantalla está, apagada, y lo dice | Después de TEST (F1)
P | e6-observabilidad-proveedores-20261225-h21 | El aviso de la pasarela apura la recarga (#1119) | No | 123
P | e6-observabilidad-proveedores-20261225-h30 | Expediente por mora solo a quien debe (#1188) | No | 240
P | e16-mora-sin-vencer-20261225 | Garantía comprueba el vencimiento | No | 230
P | e5-soporte-20261225-h3 | Reclamo de entrega de un negocio | No | 254
P | e4-app-marketplace-20261225-h3 | Quien compró ve el reclamo del comercio y contesta | No | 254
P | e11-libro-asientos-20261225-h3 | Con un reclamo de entrega abierto, la plata no vence sola | No | 254. **Tenerla en cuenta en la 250**, que libera compras vencidas
P | e5-soporte-20261225-h9 | Cola de cuentas destino por verificar (#1086) | No | Fuera de TEST por decisión (F1)
P | e5-soporte-20261225-h11 | Si KYC no contesta, no se dice que el titular no coincide | No | 182
P | e5-soporte-20261225-h18 | Un reclamo se cierra a favor solo con su devolución | No | 184
P | e4-app-marketplace-20261225-h6 | Pantalla de una cuenta suspendida | No | 241
P | e17-acceso-personas-20261225-h23 | Suspendida, ve sus cuotas y confirma ese pago | No | 241. Entra a TEST si llega con vistos
P | e1-dinero-servidor-20261225-h21 | Suspendida, ve y paga su cuota | No | 241
P | e4-app-marketplace-20261225-h9 | El tope del recargo dice su moneda (#1137) | No | 156
P | e4-app-marketplace-20261225-h14 | «Tu turno está en proceso» | No | 192
P | e1-dinero-servidor-20261225-h13 | Pago automático de la cuota (#1061) | No | Apagado en TEST
P | e17-acceso-personas-20261225-h19 | Grupos dice a quién cobrarle la cuota automática | No | Va con el pago automático
P | e1-dinero-servidor-20261225-h18 | Una operación sin tarifa se rechaza (#1121) | No | 98
P | e1-dinero-servidor-20261225-h36 | Control previo de tarifas (#1134) | No | 98
P | e1-dinero-servidor-20261225-h37 | Un tarifario incompleto no entra en vigencia (#1148) | No | 98
P | e1-dinero-servidor-20261225-h26 | De un negocio frenado no sale plata (#1118) | No | 196
P | e1-dinero-servidor-20261225-h27 | Los retiros de negocios se despachan (#1125) | No | 133 y 188
P | e1-dinero-servidor-20261225-h46 | A qué hora salió cada retiro (#1185) | No | Apoya la 196
P | e1-dinero-servidor-20261225-h28 | Costos sin tener cuenta (#1131) | No | 146
P | e1-dinero-servidor-20261225-h32 | Transferir: elegir entre dos con el mismo nombre (#1138) | No | 159: para TEST alcanza #1153
P | e1-dinero-servidor-20261225-h33 | Método del IVA con fecha (#1139) | No | 155
P | e1-dinero-servidor-20261225-h35 | Porcentajes imposibles (#1158) | No | 147. La guía lo comprueba con una consulta
P | e1-dinero-servidor-20261225-h38 | Un solo contrato para pagar por un banco (#1181) | No | 175
P | e1-dinero-servidor-20261225-h49 | Prueba del corte de 20 segundos (#1187) | No | Solo prueba, de la 194
P | e11-libro-asientos-20261225-h16 | Inversiones: sin cobro no se confirma | No | 150 y 260. Inversiones, apagadas
P | e11-libro-asientos-20261225-h18 | El aviso de un reverso dice quién lo pidió | No | 201
P | e11-libro-asientos-20261225-h19 | Repetir una cuota pagada no depende de grupos | No | 182
P | e11-libro-asientos-20261225-h20 | Reembolsos y reversos a la vista de Contabilidad | No | 180
P | e12-autenticador-20261225-h20 | Aviso a los afectados por un incidente | No | 137
P | e12-autenticador-20261225-h22 | A quien le toca cobrar y no tiene cuenta se le avisa | No | 170, a TEST solo si llega
P | e12-autenticador-20261225-h23 | Avisos de compra en confirmación y de reembolso cerrado | No | 197
P | e12-autenticador-20261225-h26 | «No contestó» no es «hay un reclamo» | No | 182
P | e12-autenticador-20261225-h28 | Una votación la cancela solo quien la propuso | No | 195
P | e13-roles-segregacion-20261225-h15 | Tarifario y reglas automáticas, entre dos personas | No | 95
P | e13-roles-segregacion-20261225-h19 | Quien no ve el documento no decide una identidad | No | Preparada: espera una decisión
P | e13-roles-segregacion-20261225-h26 | A un proveedor de pago lo activa otra persona | No | 114
P | e13-roles-segregacion-20261225-h33 | La siembra puede encender un proveedor | No | Va con la anterior
P | e13-roles-segregacion-20261225-h27 | Inversiones: devengar a mano, entre dos personas | No | 114
P | e13-roles-segregacion-20261225-h28 | Al administrador de un grupo lo cambian dos personas | No | 114
P | e13-roles-segregacion-20261225-h29 | Generar cuotas a mano pide un motivo | No | 114
P | e13-roles-segregacion-20261225-h30 | Quien aprueba ve lo que espera y puede rechazarlo | No | 114
P | e13-roles-segregacion-20261225-h31 | Una sola bandeja para la segunda persona | No | 114
P | e14-archivo-de-factura-20261225 | El archivo de la factura se sube y se guarda | No | 189
P | e14-dato-equivocado-20261225 | Un pago con un dato equivocado se corrige | No | 193
P | e14-despues-de-test-20261225 | Una factura anulada no sale en «Al día» | No | El nombre de la rama lo dice: después de TEST
P | e14-firma-extra-20261225 | Segunda aprobación de compras grandes | No | 163
P | e14-iva-declarado-20261225 | Se guarda el IVA de la factura | No | 155
P | e15-contabilidad-extracto-20261225-h17 | Control contable diario | No | 68
P | e15-contabilidad-extracto-20261225-h19 | Reembolso que queda por devolver | No | 201
P | e15-contabilidad-extracto-20261225-h7 | La cuota por QR devuelta vuelve al saldo | No | 201. El destino espera al usuario. La guía usa una consulta de esta rama
P | e17-acceso-personas-20261225-h9 | La persona lee su medida; desde cuándo queda avisada | No | 157 y 199
P | e17-acceso-personas-20261225-h20 | Tope de correos por red al entrar y al recuperar | No | En curso; amplía la 158, que ya está en `dev`
P | e18-cotizacion-diaria-20261225 | Cotización del dólar, vigente y con dos personas | No | 102
P | e18-cribado-personas-20261225 | Control de listas a personas | No | 125, 142 y 148
P | e18-saldo-maximo-20261225 | Saldo máximo por nivel | No | 92
P | e9-motor-links-20261225 | Enlaces cortos con QR (#985) | No | Fuera de TEST por decisión (F1)
P | t1-permisos-reales-20261225-h12 | Consulta de baja de avisos (#1117) | No | 138
P | t1-permisos-reales-20261225-h18 | Cada esquema de evento dice lo que se publica (#1147) | No | 161
P | t1-permisos-reales-20261225-h19 | El logro del grupo espera el descargo (#1150) | No | 167
P | t1-permisos-reales-20261225-h20 | Los avisos de un caso salen en orden (#1154) | No | 166
P | t1-permisos-reales-20261225-h8 | Pruebas con el rol real (#1110) | No | Solo pruebas
P | t1-permisos-reales-20261225-h11 | Una prueba espera los nombres (#1115) | No | Solo pruebas
P | d1-pases-20261225-h10 | Grafana con ingreso (#1030) | No | Fuera de TEST por decisión (F1)
P | d1-pases-20261225-h14 | Pruebas de navegador en el CI (#1050) | No | Fuera de TEST por decisión (F1)
P | d1-pases-20261225-h18 | Una cuenta del almacén por servicio (#1100) | No | 117 y 189
P | d1-pases-20261225-h26 | La del ERP | No | 189
P | d1-pases-20261225-h21 | La base limita quién libera una retención | No | 130
P | d1-pases-20261225-h6 | Kafka actualizado | No | 37
P | pablo/tercera-cuenta-prueba-20261225 | Tercera cuenta de prueba (#1011) | No | PR abierto de Pablo: lo decide él
P | promocion-dev-a-main-20261225 | Actualizaciones de dependencias viejas (#972) | No | Son anteriores a esta tanda
R | e7-kyp-proveedores-20261225 | Alta de negocios, listas simuladas, freno, documentos, reemplazo | No | La reemplazan las puntas locales de E7 (dc742fa6e, 0d481c6e3, dc28cc37d), que esperan el permiso del usuario. Lo del reemplazo es la 64-B y la 237; lo del freno, la 190 y la 196. **Que E7 confirme que sus puntas traen el resto**
R | e11-libro-asientos-20261225-h6 | Bandeja de retiros | No | La unión tiene otra pantalla de retiros pendientes
R | e11-libro-asientos-20261225-h2 | El rescate devuelve capital propio (#1004, cerrado) | No | Quedó una versión posterior
R | e6-observabilidad-proveedores-20261225-h14 | Todo pago por QR confirmado queda registrado (#1079) | No | Dentro de #1186
R | e6-observabilidad-proveedores-20261225-h18 | Recarga pagada tarde (#1107) | No | Dentro de #1186
R | e6-observabilidad-proveedores-20261225-h7 | No abrir expediente a quien pagó (#1019) | No | Por #1188
R | e1-dinero-servidor-20261225-h15 | Cuenta de cobro con segundo factor | No | Por #1073; faltan ocho líneas
R | e1-dinero-servidor-20261225-h39 | Transferir por nombre a una sola persona (#1146, cerrado) | No | Por #1153
R | e12-autenticador-20261225 | Autenticador del backoffice (#988, cerrado) | No | Por versiones posteriores
R | e2-app-dinero-20261225 | Cargar, pagar y retirar (#980, cerrado) | No | Por versiones posteriores
R | e13-roles-segregacion-20261225-h24 | Una línea de una prueba | No | Sin efecto
R | e14-erp-comercial-20261225 | Moneda, tope y dos personas en la compra | No | Por #1177
R | e15-contabilidad-extracto-20261225 | Matriz de cobertura contable | No | Por versiones posteriores
R | e17-acceso-personas-20261225-h11 | A quién cobrarle la cuota automática | No | Por la -h19
R | e17-acceso-personas-20261225-h21 | Una prueba que no se cruza | No | Una línea
R | t2-integracion-20261225 | Uniones provisorias de T2 | No | Eran para probar
R | pablo/prueba-cu10-aislada-20261225 | Una prueba aislada (#1015, cerrado) | No | Una línea
'''.strip().split('\n')
F = [[c.strip() for c in l.split(' | ')] for l in T]; assert all(len(f) == 5 for f in F), [f for f in F if len(f) != 5]
n = [f[1] for f in F]; assert len(n) == len(set(n)), 'repetida'
assert set(n) == set(G), (set(G) - set(n), set(n) - set(G))
corto = lambda r: re.sub(r'-20261225', '', r)
def tabla(c): return ['| Rama y commit | Qué hace | ¿La app o las webs ya dependen? | Por qué quedó afuera, y qué hacer |', '|---|---|---|---|'] + [f'| `{corto(r)}` {G[r][0]} | {q} | {d} | {p} |' for k, r, q, d, p in F if k == c]
k = lambda c: sum(f[0] == c for f in F)
o = f"""# Qué quedó afuera de `dev`

Pedido de la orquestadora, 25/12 23:24 UTC. Compara las 416 ramas de esta tanda con #1189 (1c25e8e20) más las 23 puntas publicadas de la última unión y de la visual. Sale de `ensayo/que-quedo-afuera.py`; los commits, uno por uno, están en `evidencia/ramas-con-algo-afuera.txt`.

**Cómo se hizo.** Commit por commit: primero por ancestro; después por archivo idéntico en cualquier momento de la historia de la unión; y lo que quedaba, línea por línea contra todos los archivos de la unión. Quedan sin contar documentos, capturas y lo que se genera solo. Encuentra el caso de T2 (c481a129b) sin buscarlo. De 1.010 commits fuera por ancestro, 579 son solo documentos y 376 tienen algo que no está. Están en {len(F)} ramas.

| Clase | Ramas |
|---|---|
| Olvido: terminado o casi, y nadie lo sumó ni lo anotó | {k('O')} |
| Para confirmar con su dueña | {k('C')} |
| A propósito, para después | {k('P')} |
| Reemplazado | {k('R')} |

**Lo clasifiqué yo**, cruzando condiciones, PR, reportes y mensajes. «A propósito» quiere decir que hay una condición o una decisión escrita, no que la dueña lo haya confirmado hoy.

## 1. Olvidos

"""
o += '\n'.join(tabla('O')) + '\n\n## 2. Rutas que se llaman y no existen\n\n' + """Las rutas que piden la app, el backoffice, la web y el portal, contra los contratos de los 17 servicios en 1c25e8e20 y en las 23 puntas.

| Quién | Ruta | Qué pasa |
|---|---|---|
| **App** | `GET /conversaciones/{id}/adjuntos/{id}/contenido` | No existe: las fotos y los audios del chat no se ven. Condición 262 |
| `notificaciones` | `GET /grupos/{id}/destinatarios-de-avisos` | El código dice «endpoint faltante». Es para los recordatorios de cuotas, y está apagado (`NOTIFICACIONES_CONSULTAS_HABILITADO` en `false`). **No encenderlo** hasta que `grupos` la tenga |
| Backoffice, web y portal | Ninguna | 228 rutas; las 2 que marca el control son del ERP, se arman con una variable, y existen |

La app no tenía este control: `ensayo/rutas-app.py` revisa 72 llamadas. **El CI corre el de las webs solo para el portal.** Conviene sumar los tres; no lo toqué.

**Al revés, servidor sin pantalla:** además de las cinco rutas de E11 `-h15`, `GET /publicidad/compras/trabadas` no la llama nadie. Que E3 diga quién la usa.

## 3. Para confirmar

""" + '\n'.join(tabla('C')) + '\n\n## 4. A propósito, para después\n\n' + '\n'.join(tabla('P')) + '\n\n## 5. Reemplazado\n\n' + '\n'.join(tabla('R')) + """

## No cubierto

- **Lo que está solo en el contenedor de E2, E7, E8, E9 y E10**, sin subir: no lo puedo ver.
- La mezcla de las 23 puntas todavía no existe: comparé contra cada una, no contra el resultado. Un choque mal resuelto puede perder algo. **Repetir esto sobre la última unión ya armada.**
- Una línea igual en otro archivo cuenta como presente, y una reescrita cuenta como ausente. Un commit al que le faltan una o dos líneas, y tiene el resto, no se lista.
- Las rutas se comparan por dirección y método, no por campos, permisos ni eventos.
- No ejecuté nada: es lectura de código.
"""
(D / 'QUE-QUEDO-AFUERA.md').write_text(o); print({c: k(c) for c in 'OCPR'}, len(F))
