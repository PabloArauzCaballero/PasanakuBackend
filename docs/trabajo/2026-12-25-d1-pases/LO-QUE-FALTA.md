# Lo que falta aprobar para TEST: 30

Generado el 25/12, 22:49 UTC, mirado contra GitHub ese día, con las correcciones de F1. «Unión» es donde comprobé que está el commit, o donde F1 la espera. Sale de `ensayo/lo-que-falta.py`. Cuenta la aprobación sobre el commit exacto, escrita en el PR o confirmada por F1, que la cita al fusionar.

| # | Condición | Dueña | Revisora | Unión | Qué falta |
|---|---|---|---|---|---|
| 116 | Los documentos de identidad los abre solo Cumplimiento | E13 y E7 | R4 y R6 ya aprobaron la de E13; R4 y R6 revisan la de E7 | 9 (#1175) y última | La parte de E7, en daf1031ba sin subir: pasarla a la base actual, el permiso del usuario, revisión y CI |
| 65 | Registrar o cambiar la cuenta destino de una persona pide código | E2 | R1 | 9 | Subir la app (`-h7`) |
| 205 | #1160 no llega a TEST sin la app que maneja AP-CU11-25 (segundo retiro igual con el primero en camino) | E2 | R1 | 9 | Subir la app (`-h4`) |
| 208 | La persona registra su cuenta bancaria desde la app con la segunda confirmación que pide el servidor, y cada rechazo de cargar, registrar y  | E2, con E4 | R1 | 9 | Subir la app (`-h7`); los textos de E4, aprobados. E8 la repite con servicios reales |
| 181 | Un reintento de una salida de dinero devuelve el resultado de la primera, aunque otro servicio no responda o se haya cerrado la app | E1, E6, E2 | R1 y R4 | 5 y 6 en `dev`, y 9 | La app `-h4` de E2, y el visto escrito de #1151 |
| 120 | Solo quien atiende hoy un negocio lee sus chats | E7 | R4 | última | Escrita en dc28cc37d, sin subir: espera el permiso del usuario |
| 216 | Un control contra listas simuladas se muestra como simulado en el alta y en Cumplimiento, y producción no arranca con ellas | E7 | R4 y R2 | última | Escrita en ff485599b, sin subir: espera el permiso del usuario |
| 218 | Lo que ve un usuario del negocio en la analítica respeta las sucursales que tiene asignadas | E7 | R4 | última | Escrita en 873594312, sin subir: espera el permiso del usuario |
| 58 | Una dependencia caída no hace que Kong deje afuera a un servicio entero | E10 | R4 ya dio conforme | 9 (4452dfc2a), copiado en f0d2fa3be, mismo cambio | Que E10 y R4 digan por escrito que la cierra |
| 209 | El borde distingue un servicio caído de una respuesta de error puntual, y un archivo inexistente se contesta como tal | E10 y T1 | R4 | #1182, dentro de la 9 (4452dfc2a); el resto, última | Un segundo arreglo, de T1, después de #1182; y probarla con servicios reales (E8) |
| 38 | Una devolución de cuota pagada por QR no puede figurar hecha sin mover la plata | E5 | R5, R7 y R1 | última (d430fcbb1, contiene la 219); **frena** | Los tres vistos, y T2 en ejecución. La función completa va después de TEST |
| 238 | El cierre diario se completa cada día y hay extractos | E15 | R7 y R1; E4 repite | última; **frena** | Los dos arreglos juntos (E15), los vistos, y el detalle para cerrar los días atrasados |
| 203 | Toda recarga cobrada por el proveedor termina acreditada una sola vez o visible para Tesorería con alarma y aviso, también si se confirma ta | E6 | R1, R7 y T2 | última (#1186, 3a3b02238) | En revisión |
| 214 | Cumplimiento resuelve una apelación desde el backoffice, con otra persona, y quien apeló ve el resultado en la app | E16 | R2; R4 ya aprobó | última | Que R2 confirme sobre 17fee4237; ya aprobó eec0052ab |
| 215 | La campana de la app muestra los avisos de la persona, los conserva al cerrar y cuenta bien los no leídos | E8, con V1 | R2 | última | En el mismo commit que la 63 |
| 224 | Tocar un aviso y «Ver mis grupos» llevan siempre a la pantalla que corresponde | E8, con V1 | R2 | última | En el mismo commit que la 63 |
| 63 | La persona puede leer sus avisos dentro de la app | E8 | R2 | última | Escrita, sin subir (045ff96ec, destino `-h5`) |
| 111 | Las fotos se guardan sin metadatos | E9 | R3 | última | Escrita en c82a92772, sin subir: espera el permiso del usuario |
| 127 | Subir archivos comprueba permiso y peso antes de leer, y mantiene acotada la memoria | E9 | R3 | última | En el mismo commit que la 111 |
| 217 | Un hecho contable que queda en espera o es rechazado avisa con una alarma a una persona, no solo en el registro | E6 y E14 | R5 | última, **obligatoria** | Hecha en 56a63aaeb; falta R5 |
| 225 | El detalle de un grupo iniciado dice «En curso» y los indicadores lo cuentan | E11 y E2 | R2 (R7 si toca indicadores de plata) | última, si llega | Servidor de E11 en 7bf800bba. Pantalla de E2 en 0d7ca0e32, sin subir: espera el permiso del usuario. No frena (orquestadora) |
| 202 | Decisión del usuario del 2026-12-25 («Visuales antes de TEST»): la tanda visual está en dev, con pantallas miradas en 360/412/768, claro y o | V1; E2 (dinero en la app); E10 (webs) | R1, R2 y R6 | última | V1 publicada (dfc28e5fe): sacarle la carpeta de una skill. Extracto de E15 en 5999c53de. E2, local sin subir (51a91b5e6): falta Pagar la cuota, mirar 412 y 768 y regenerar imágenes de referencia. E10, local sin subir (ca1d5d9bb): faltan sus pantallas de escritorio. Ficha de tabla de E16 en 16b8adbb6: falta R3. ERP de E14, mirado: 3fba12321 va en la última unión; falta R6. El resto, en CONTROL-VISUAL.md. E4: nada pendiente. E8: nada pendiente |
| 228 | La pantalla de saldo no hace una llamada por grupo | E1 | R1 | última | Medida: de 5,05 a 0,34 segundos con 16 grupos. Falta la regresión |
| 239 | «Cambiar contraseña» funciona en la app, de punta a punta | E4 | R2 y R6 | última (4f0820f48); **frena** | Los dos vistos |
| 240 | No se abre un expediente por mora a quien ya pagó o tiene la cuota reprogramada | E6 | R1 | última (#1188), si llega con visto | E6 rehace el arreglo. No frena: si no llega, pasa a producción (orquestadora) |
| 243 | La declaración de «Verificación adicional» se envía desde la app y se confirma | E4 | R2 y R4 | última | En trabajo; no tengo el commit |
| 244 | «Tus dispositivos» en la app, en su forma mínima, con el camino a cambiar la contraseña | E4 | R2 | última | En trabajo; no tengo el commit |
| 7 | #977 con sucursal validada y alta de proveedor completa | E7 y T2 | R2 | ya en `dev`; depende de la 216 y la 218 | T2 la recorre sobre la 8+9. Se completa recién con la 216 desplegada. En local, 121 de 122 comprobaciones; la que falta es la 218 |
| 70 | En TEST nadie suspende cuentas, salvo una persona de prueba, y ninguna suspensión ocurre sola | E17 y T2 | R4 | la guía; el arreglo de E17 entra si llega con vistos | Que E17 confirme que ninguna suspensión ocurre sola (si hay alguna, frena hasta apagarla). La pantalla es la 241, de producción |
| 204 | Pasos previos del pase, con freno si fallan: topics de Kafka declarados creados antes de arrancar, cuentas de servicio resincronizadas y aut | D1 y T1 | orquestadora | la guía, y la 8 | Entrar la 8 (alarmas) y repetir los frenos en el ensayo final |

**Pueden entrar, sin frenar** (orquestadora): los tableros propios de E16 (`-h26`, 60294bd29), con R5 y R7 conformes (F1); falta el visto de R6 sobre ese commit; y los anuncios de E8 (7bf190961), con revisión. Si no llegan a la última unión, van inmediatamente después de TEST.

**Van a TEST sin número de condición** (orquestadora), ya aprobado y chocando con `dev`: #1047 en 3e83e1174 (R5), avisos preparados que quedaban para siempre; y 3f82db068 (E15), una entrega adelantada ya no traba la lectura de su cobertura, con el visto de R7 por mensaje a F1. #1019 no entra: lo reemplaza #1188, condición 240 (F1). El enlace de E4 va en 945602c17, con el visto de R2. Tampoco entran #985, #1030, #1044, #1050, #1064, #1078, #1086 y #1137 (F1); los iconos de Soporte (46ba50976) sí, con el visto de R2.
