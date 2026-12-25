# Lo que falta aprobar para TEST: 43

Mirado contra GitHub el 25/12, 21:50 UTC. «Unión» es donde comprobé que está el commit, o donde F1 la espera. Sale de `ensayo/lo-que-falta.py`. Una aprobación cuenta cuando está escrita sobre el commit exacto.

| # | Condición | Dueña | Revisora | Unión | Qué falta |
|---|---|---|---|---|---|
| 28 | La comisión devengada entra al mayor | E15 | R7, por mensaje | E14, #1177 | Veredicto escrito sobre 91049fa22 |
| 30 | `CONSUMO_DE_SOCIOS_HABILITADO` encendido | E15 | R7, por mensaje | E14, #1177 | Igual que la 28 |
| 94 | Un presupuesto lo aprueba otra persona | E14 | R7 y R6 | E14, #1177 | Veredictos escritos sobre 7f590752d; R5 ya está |
| 104 | La liquidación de publicidad cubre solo meses terminados, y todo consumo queda facturado o pendiente | E14 | R7; R5 ya aprobó | E14, #1177 | Igual que la 94 |
| 121-A | Los cobros y pagos del ERP emiten su aviso y se muestran «sin asentar» | E14 | R7 y R6 | E14, #1177 | Igual que la 94 |
| 48 | Dar de alta a personal con permisos críticos pide una segunda persona | E13 | R6 y R4 | 9 (#1175) | R4: no conforme en 67d7ce791; falta sobre d9c1ca228. La 9 trae todo menos 3 commits |
| 56 | Quien aprueba sumar un permiso a un rol ve quiénes lo reciben, y si la lista cambió se vuelve a pedir | E13 | R6 y R4 | 9 (#1175) | Igual que la 48 |
| 78 | Cada rol sembrado puede terminar las tareas de su cargo en el backoffice, y no hay tarea que ningún rol pueda terminar | E13 | R6 y R4 | 9 (#1175) | Igual que la 48; dice 0 tareas que nadie pueda terminar |
| 93 | Acreditar y conciliar piden permisos distintos | E13 | R6 y R4 | 9 (#1175) | Igual que la 48 |
| 116 | Los documentos de identidad los abre solo Cumplimiento | E13 y E7 | R6 y R4 | 9 (#1175) | Igual que la 48; confirmar la parte de E7 |
| 53 | Si se deshace el pago de una compra, el negocio deja de verla cobrada | E3 | R1; R2 ya aprobó | 9 (#1178) | R1 sobre 9acea03e6. A la 9 le falta ese último commit |
| 54 | Si `tarifas` se corta al cotizar, el cobro al negocio se retoma solo | E3 | R1; R2 ya aprobó | 9 (#1178) | Igual que la 53 |
| 97 | Un pago al negocio que quedó a mitad se retoma solo cuando `tarifas` vuelve | E3 | R1; R2 ya aprobó | 9 (#1178) | Igual que la 53 |
| 88 | Una operación que cruza un umbral acumulado se completa y queda registrada para evaluar | E18 | R4 y R6 | 9, adentro | Veredictos escritos |
| 194 | Tope único de duración en el servidor para cada salida de dinero (TEST) | E1 | R7 | 9 (#1170) | R7 sobre c7c480e1c. A la 9 le faltan 2 commits |
| 65 | Registrar o cambiar la cuenta destino de una persona pide código | E2 | R1 | 9 | Subir la app (`-h7`) |
| 205 | #1160 no llega a TEST sin la app que maneja AP-CU11-25 (segundo retiro igual con el primero en camino) | E2 | R1 | 9 | Subir la app (`-h4`) |
| 208 | La persona registra su cuenta bancaria desde la app con la segunda confirmación que pide el servidor, y cada rechazo de cargar, registrar y  | E2, con E4 | R1 | 9 | Subir la app (`-h7`); E8 la repite con servicios reales |
| 181 | Un reintento de una salida de dinero devuelve el resultado de la primera, aunque otro servicio no responda o se haya cerrado la app | E1, E6, E2 | R1 y R4 | 5 en `dev`, 6 y 9 | La app `-h4` de E2, y el visto escrito de #1151 |
| 176 | En las listas del backoffice, abrir una ficha justo después de buscar siempre funciona | E16 | R6 | 6, adentro | Veredicto escrito de R6 sobre #1145 |
| 198 | La persona titular consulta, responde y apela una medida sobre su propia cuenta, probado con su rol real de base | E17 | R4 | 6, adentro | R4 dio conforme a la unión; confirmar que cierra la condición |
| 64-A | Reemplazar a un integrante y disolver un grupo quedan apagados hasta estar completos | E7 | R4 | última | Partir la rama grande en PR; puede pasar a después si entra la 185 |
| 120 | Solo quien atiende hoy un negocio lee sus chats | E7 | R4 | última | Partir la rama grande en PR |
| 216 | Un control contra listas simuladas se muestra como simulado en el alta y en Cumplimiento, y producción no arranca con ellas | E7 | R4 y R2 | última | Primer PR de la rama grande |
| 218 | Lo que ve un usuario del negocio en la analítica respeta las sucursales que tiene asignadas | E7 | R4 | última | Partir la rama grande en PR |
| 58 | Una dependencia caída no hace que Kong deje afuera a un servicio entero | E10 | R4 ya dio conforme | última (#995) | Que E10 y R4 digan por escrito que la cierra |
| 209 | El borde distingue un servicio caído de una respuesta de error puntual, y un archivo inexistente se contesta como tal | E10 y E3 | R3; R4 vio la parte de Kong | última (#995) y 9 (#1178) | Probarla con servicios reales (E8) |
| 210 | El detalle de un integrante del grupo responde en la app, respetando quién puede ver el contacto y con qué consentimiento | T1 | R4; R2 ya aprobó la app | última (#1179) | R4 en el servidor |
| 219 | Los reembolsos de cuota cumplen la misma separación de personas que los reversos y las comisiones | E5 | R5 | última (#1174) | Confirmar que está en c8a576eb2, que R5 ya aprobó |
| 203 | Toda recarga cobrada por el proveedor termina acreditada una sola vez o visible para Tesorería con alarma y aviso, también si se confirma ta | E6 | R1, R7 y T2 | última (#1107) | Veredictos y el control contra el proveedor |
| 214 | Cumplimiento resuelve una apelación desde el backoffice, con otra persona, y quien apeló ve el resultado en la app | E16 | R6 y R4 | última | Abrir PR; está en eec0052ab |
| 215 | La campana de la app muestra los avisos de la persona, los conserva al cerrar y cuenta bien los no leídos | E8, con V1 | R2 | última | Subir la rama |
| 224 | Tocar un aviso y «Ver mis grupos» llevan siempre a la pantalla que corresponde | E8, con V1 | R2 | última | Va con la 215 |
| 63 | La persona puede leer sus avisos dentro de la app | E8 | R2 | última | Subir la rama `-h5` |
| 111 | Las fotos se guardan sin metadatos | E9 | sin asignar | última | Subir la rama de fotos |
| 127 | Subir archivos comprueba permiso y peso antes de leer, y mantiene acotada la memoria | E9 | sin asignar | última | Subir la rama |
| 217 | Un hecho contable que queda en espera o es rechazado avisa con una alarma a una persona, no solo en el registro | E6 y E14 | R3 y R7 | última | No encontré rama; #1177 la pide antes de fusionar |
| 225 | El detalle de un grupo iniciado dice «En curso» y los indicadores lo cuentan | E11, E2, E16 | sin asignar | última | No encontré rama |
| 197 | Avisar a la persona cuando su reembolso se cierra porque la cuota ya fue revertida | E12 | sin asignar | ninguna | Está en a615e5528; puede pasar a después |
| 202 | Decisión del usuario del 2026-12-25 («Visuales antes de TEST»): la tanda visual está en dev, con pantallas miradas en 360/412/768, claro y o | V1, V2, V3 | R1, R2 y R6 | última | Solo encontré la rama de V1 (dfc28e5fe) |
| 7 | #977 con sucursal validada y alta de proveedor completa | E7 y T2 | R2 | ya en `dev` | Un alta de proveedor completa, de punta a punta |
| 70 | Quien tiene la cuenta suspendida ve qué pasa, hasta cuándo y cómo responder, y puede pagar sus cuotas y escribir a soporte | E17 | R4 | ya en `dev` | Que E17 confirme su parte |
| 204 | Pasos previos del pase, con freno si fallan: topics de Kafka declarados creados antes de arrancar, cuentas de servicio resincronizadas y aut | D1 y T1 | orquestadora | la guía, y la 8 | Entrar la 8 (alarmas) y repetir los frenos en el ensayo final |
