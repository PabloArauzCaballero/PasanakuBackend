# Lo que falta aprobar para TEST: 33

Mirado contra GitHub el 25/12, 22:20 UTC, con las correcciones de F1. «Unión» es donde comprobé que está el commit, o donde F1 la espera. Sale de `ensayo/lo-que-falta.py`. Cuenta la aprobación sobre el commit exacto, escrita en el PR o confirmada por F1, que la cita al fusionar.

| # | Condición | Dueña | Revisora | Unión | Qué falta |
|---|---|---|---|---|---|
| 48 | Dar de alta a personal con permisos críticos pide una segunda persona | E13 | R4; R6 ya aprobó | 9 (#1175) | R4 sobre la punta actual, 6fff11535 |
| 56 | Quien aprueba sumar un permiso a un rol ve quiénes lo reciben, y si la lista cambió se vuelve a pedir | E13 | R4; R6 ya aprobó | 9 (#1175) | Igual que la 48 |
| 78 | Cada rol sembrado puede terminar las tareas de su cargo en el backoffice, y no hay tarea que ningún rol pueda terminar | E13 | R4; R6 ya aprobó | 9 (#1175) | Igual que la 48; dice 0 tareas que nadie pueda terminar |
| 93 | Acreditar y conciliar piden permisos distintos | E13 | R4; R6 ya aprobó | 9 (#1175) | Igual que la 48 |
| 116 | Los documentos de identidad los abre solo Cumplimiento | E13 y E7 | R4; R6 ya aprobó | 9 (#1175) | Igual que la 48; confirmar la parte de E7 |
| 65 | Registrar o cambiar la cuenta destino de una persona pide código | E2 | R1 | 9 | Subir la app (`-h7`) |
| 205 | #1160 no llega a TEST sin la app que maneja AP-CU11-25 (segundo retiro igual con el primero en camino) | E2 | R1 | 9 | Subir la app (`-h4`) |
| 208 | La persona registra su cuenta bancaria desde la app con la segunda confirmación que pide el servidor, y cada rechazo de cargar, registrar y  | E2, con E4 | R1 | 9 | Subir la app (`-h7`); los textos de E4, aprobados. E8 la repite con servicios reales |
| 181 | Un reintento de una salida de dinero devuelve el resultado de la primera, aunque otro servicio no responda o se haya cerrado la app | E1, E6, E2 | R1 y R4 | 5 en `dev`, 6 y 9 | La app `-h4` de E2, y el visto escrito de #1151 |
| 176 | En las listas del backoffice, abrir una ficha justo después de buscar siempre funciona | E16 | R6 | 6, adentro | Veredicto escrito de R6 sobre #1145 |
| 64-A | Reemplazar a un integrante y disolver un grupo quedan apagados hasta estar completos | E7 | R4 | última | Partir la rama grande en PR; puede pasar a después si entra la 185 |
| 120 | Solo quien atiende hoy un negocio lee sus chats | E7 | R4 | última | Escrita en dc28cc37d, sin subir: espera el permiso del usuario |
| 216 | Un control contra listas simuladas se muestra como simulado en el alta y en Cumplimiento, y producción no arranca con ellas | E7 | R4 y R2 | última | Escrita en ff485599b, sin subir: espera el permiso del usuario |
| 218 | Lo que ve un usuario del negocio en la analítica respeta las sucursales que tiene asignadas | E7 | R4 | última | Escrita en 873594312, sin subir: espera el permiso del usuario |
| 58 | Una dependencia caída no hace que Kong deje afuera a un servicio entero | E10 | R4 ya dio conforme | 8 y 9, como commit suelto | Que E10 y R4 digan por escrito que la cierra |
| 209 | El borde distingue un servicio caído de una respuesta de error puntual, y un archivo inexistente se contesta como tal | E10 y T1 | R4 | última | Un segundo arreglo, de T1, después de #1182; y probarla con servicios reales (E8) |
| 210 | El detalle de un integrante del grupo responde en la app, respetando quién puede ver el contacto y con qué consentimiento | T1 | R4; R2 ya aprobó la app | última (#1179) | R4 en el servidor |
| 219 | Los reembolsos de cuota cumplen la misma separación de personas que los reversos y las comisiones | E5 | R5 | última, si R5 la aprueba; no frena, salvo que R5 indique lo contrario | Vistos. `grupos` se despliega antes que `aportes` |
| 203 | Toda recarga cobrada por el proveedor termina acreditada una sola vez o visible para Tesorería con alarma y aviso, también si se confirma ta | E6 | R1, R7 y T2 | última (#1186, 3a3b02238) | En revisión |
| 214 | Cumplimiento resuelve una apelación desde el backoffice, con otra persona, y quien apeló ve el resultado en la app | E16 | R6 y R4 | última | Los vistos sobre 17fee4237 |
| 215 | La campana de la app muestra los avisos de la persona, los conserva al cerrar y cuenta bien los no leídos | E8, con V1 | R2 | última | En el mismo commit que la 63 |
| 224 | Tocar un aviso y «Ver mis grupos» llevan siempre a la pantalla que corresponde | E8, con V1 | R2 | última | En el mismo commit que la 63 |
| 63 | La persona puede leer sus avisos dentro de la app | E8 | R2 | última | Escrita, sin subir (aefee4756, destino `-h5`) |
| 111 | Las fotos se guardan sin metadatos | E9 | R3 | última | Escrita en c82a92772, sin subir: espera el permiso del usuario |
| 127 | Subir archivos comprueba permiso y peso antes de leer, y mantiene acotada la memoria | E9 | R3 | última | En el mismo commit que la 111 |
| 217 | Un hecho contable que queda en espera o es rechazado avisa con una alarma a una persona, no solo en el registro | E6 y E14 | R5 | última, **obligatoria** | Hecha en 56a63aaeb; falta R5 |
| 225 | El detalle de un grupo iniciado dice «En curso» y los indicadores lo cuentan | E11, E2, E16 | R2 (R7 si toca indicadores de plata) | última, si llega | No encontré rama; no frena el pase (orquestadora) |
| 202 | Decisión del usuario del 2026-12-25 («Visuales antes de TEST»): la tanda visual está en dev, con pantallas miradas en 360/412/768, claro y o | V1; E2 (dinero en la app); E10 (webs) | R1, R2 y R6 | última | V1 publicada (dfc28e5fe): sacarle la carpeta de una skill. Extracto de E15 en 5999c53de. E2, local sin subir (280bffac5): falta Pagar la cuota, mirar 412 y 768 y regenerar imágenes de referencia. E10, local sin subir (ca1d5d9bb): faltan sus pantallas de escritorio. El resto, en CONTROL-VISUAL.md. E4: nada pendiente. E8: nada pendiente |
| 227 | Pagar la cuota con saldo funciona aunque la persona esté en muchos grupos (arreglo de Pablo en #1183) | Pablo (#1184), con E1 | R1 y R7 | última (#1184, b7a5c228c) | Los vistos sobre ese commit |
| 228 | La pantalla de saldo no hace una llamada por grupo | E1 | R1 | última, si aplica | Que E1 mida: es de TEST solo si la pantalla de saldo tarda más de 1 segundo |
| 7 | #977 con sucursal validada y alta de proveedor completa | E7 y T2 | R2 | ya en `dev` | Un alta de proveedor completa, de punta a punta |
| 70 | Quien tiene la cuenta suspendida ve qué pasa, hasta cuándo y cómo responder, y puede pagar sus cuotas y escribir a soporte | E17 | R4 | ya en `dev` | Que E17 confirme su parte |
| 204 | Pasos previos del pase, con freno si fallan: topics de Kafka declarados creados antes de arrancar, cuentas de servicio resincronizadas y aut | D1 y T1 | orquestadora | la guía, y la 8 | Entrar la 8 (alarmas) y repetir los frenos en el ensayo final |

**Pueden entrar, sin frenar** (orquestadora): los tableros propios de E16 (`-h26`, 60294bd29), con el visto de R6 y el de R5 sobre ese commit; y los anuncios de E8 (7bf190961), con revisión. Si no llegan a la última unión, van inmediatamente después de TEST.

**Van a TEST sin número de condición** (orquestadora), ya aprobado y chocando con `dev`: #1047 en 3e83e1174 (R5), avisos preparados que quedaban para siempre. #1019 no entra: `dev` ya lo resuelve de otra forma (F1). Tampoco entran #985, #1030, #1044, #1050, #1064, #1078, #1086 y #1137 (F1); los iconos de Soporte (46ba50976) sí, con el visto de R2.

**Sin definir:** la 230 (garantía comprueba el vencimiento antes de abrir un caso). E16 dice si es de TEST.
