# Lo que falta aprobar para TEST: 39

Generado el 26/12, 02:22 UTC, mirado contra GitHub ese día, con las correcciones de F1. «Unión» es donde comprobé que está el commit, o donde F1 la espera. Sale de `ensayo/lo-que-falta.py`. Cuenta la aprobación sobre el commit exacto, escrita en el PR o confirmada por F1, que la cita al fusionar.

| # | Condición | Dueña | Revisora | Unión | Qué falta |
|---|---|---|---|---|---|
| 116 | Los documentos de identidad los abre solo Cumplimiento | E13 y E7 | R4 y R6 ya aprobaron la de E13; falta la de E7 | 9 (#1175) y última | E7, con la 216 y la 218 en fdc8a8828, con sus pruebas en verde. Suma una tabla y tres columnas al esquema. Sin subir: espera el permiso del usuario |
| 65 | Registrar o cambiar la cuenta destino de una persona pide código | E2 | R1 | 9 | La app, dentro de 151e59329 de E2, sin subir: espera el permiso del usuario |
| 205 | #1160 no llega a TEST sin la app que maneja AP-CU11-25 (segundo retiro igual con el primero en camino) | E2 | R1 | 9 | La app, dentro de 151e59329 de E2, sin subir: espera el permiso del usuario |
| 208 | La persona registra su cuenta bancaria desde la app con la segunda confirmación que pide el servidor, y cada rechazo de cargar, registrar y  | E2, con E4 | R1 | 9 | La app, dentro de 151e59329 de E2, sin subir; los textos de E4, aprobados. E8 la repite con servicios reales |
| 181 | Un reintento de una salida de dinero devuelve el resultado de la primera, aunque otro servicio no responda o se haya cerrado la app | E2; lo de E1 y E6, listo | R1 | 5 y 6 en `dev`, y 9 | Solo la app de E2, dentro de 151e59329: espera el permiso del usuario |
| 120 | Solo quien atiende hoy un negocio lee sus chats | E7 | R4 | última | Escrita en 340c17f53, sin subir: espera el permiso del usuario |
| 216 | Un control contra listas simuladas se muestra como simulado en el alta y en Cumplimiento, y producción no arranca con ellas | E7 | R4 y R2 | última | Dentro de fdc8a8828 (E7), sin subir: espera el permiso del usuario |
| 218 | Lo que ve un usuario del negocio en la analítica respeta las sucursales que tiene asignadas | E7 | R4 | última | Dentro de fdc8a8828 (E7), sin subir: espera el permiso del usuario |
| 209 | El borde distingue un servicio caído de una respuesta de error puntual, y un archivo inexistente se contesta como tal | E10 y T1 | R4 | #1182, dentro de la 9 (c801b368c); #1193 de T1 (1ce683ec4), dentro de 88e35be31 | El visto de R4 en #1193, y probarla con servicios reales (E8) |
| 238 | El cierre diario se completa cada día y hay extractos | E15 | R7 y R1; E4 repite | última (b09415008, que ya trae #1184); **frena** | Los vistos. El paso para los días atrasados ya está en la guía |
| 245 | La pantalla de una recarga sin QR muestra cómo terminó | E2 | R1 | última | Dentro de 151e59329, sin subir: espera el permiso del usuario |
| 284 | Reintentar una operación de dinero desde la app es siempre la misma operación | E2 | R1; E4 la ejecuta | última, o la corrida chica; **frena** | Dentro de 151e59329, sin subir: espera el permiso del usuario. E4 ya probó la compra, y pasa; faltan retiro, transferencia, QR, cuota y cuenta destino |
| 285 | Las fotos y audios que ve otra persona se entregan sin los datos que agrega el teléfono | E5, con E3 | R4 y R5 | última, o la corrida chica | Los vistos sobre 453031e1c. Alcanza a las fotos de chat, soporte y perfil; lo ya guardado se limpia al entregarlo, sin tocar el original. Limpiar al subir es la 111, de E9 |
| 286 | Una transferencia igual a una reciente pide confirmar, como el retiro (corrida chica) | E1 y E2 | R1 y R7 | la corrida de la cuota, con la app de E2 (F1) | Servidor de E1 en 0c9c8e696. La app, dentro de 151e59329 de E2, sin subir: espera el permiso del usuario. **La app se publica antes que el servidor** |
| 258 | El cambio de contraseña, del lado del servidor | E17, con E4 | R5 y R4 | última: 9c383692c, ya dentro de 88e35be31; **frena** | Los vistos sobre 9c383692c |
| 261 | Efectos de un descargo aceptado, comprobados en ejecución | E6 | R1 y R7, y T2 | última, o una corrida chica propia; **obligatoria** | CI y los vistos sobre 75a436eb2 (#1194). La consulta ya está probada y en la guía |
| 262 | Las fotos y los audios del chat se ven, y solo los ve quien está en la conversación | E5 | R3 y R4; T2 la prueba | última | Fotos y audios, a8bb4bfea: con visto y ya en la base. Faltan los vistos de 3a4f7ad0f (operación adjunta) y b327a4b0f («te respondieron»), en `-h27`. «Mis reclamos», en preparación |
| 269 | Pantallas de salir del grupo y ver mi reparto, y la bandeja de Contabilidad | E11 | R1 y R2 | última, o la corrida chica de la 261 | Pasar las pantallas desde la `-h15` (dfd552f66) |
| 270 | El asiento de una transferencia entre personas, comprobado en ejecución | E15 | R1 y R7 | última, o la corrida chica; **frena** | Los vistos sobre ed885bb6c (`-h25`, sobre 88e35be31). Los dos guiones ya están probados y en la guía |
| 275 | Comparación de todas las ramas contra lo que entra, repetida sobre la última unión | D1 | orquestadora | última | Hecha sobre 26e19ad9f, bien. Falta repetirla sobre lo que entre después: #1200, la corrida chica, la cuota y la visual; es condición del pase |
| 276 | Al quitar un acceso o un permiso, quien lo tenía deja de usarlo enseguida | E13 | R5 y R4 | última: 7f9fa697e, dentro de 26e19ad9f | R5 la aprobó (por mensaje de F1). Falta R4, y la CI |
| 234 | Simular recargas y retiros se ve en la web y en el menú de TEST, y no existe en producción (#1014 y #1023) | E5 (#1023) y D1 (#1014) | R1 y R4 en #1023, y T2; R6 cerró lo suyo; #1014 ya aprobado por R1 | última | Los vistos finales sobre 482350fc0 |
| 277 | El negocio ve y contesta los mensajes de sus clientes en su bandeja | E7, con E3 | R2; T2 la prueba | última, o la corrida chica; **frena** | Se cierra con 340c17f53 (E7, la de la 120), sin subir: espera el permiso del usuario. Después, E3 prueba contestar desde el negocio, que el mensaje llegue a la app de quien compra, y que un negocio ajeno no pueda leer ni contestar |
| 279 | Tesorería abre la pantalla de pagos a proveedores y paga | E14 | R6 y R1 | última, o la corrida chica | No tengo el commit |
| 296 | Los audios del chat grabados con Android se aceptan igual que los del iPhone (corrida chica) | E5 | R5 y R4 | la corrida chica | No tengo el commit |
| 299 | El despliegue reintenta solo si el cambio de base choca con un trabajo en curso | T1 | R4 | la corrida chica, si no la demora | Sin commit todavía. Se prueba provocando el choque de verdad. **No frena:** si no llega, va después de TEST, y la guía ya lo evita |
| 280 | SUPER_ADMIN no pierde ningún permiso frente a dev, incluida la lectura del libro, hasta que el usuario lo decida | E11 | R4 y R5 | última: 73e5698ae, ya dentro de 88e35be31 | Los vistos. Es solo la lectura del libro de asientos; las fotos del documento quedan fuera de SUPER_ADMIN a propósito (116) |
| 215 | La campana de la app muestra los avisos de la persona, los conserva al cerrar y cuenta bien los no leídos | E8, con V1 | R2 | última | En el mismo commit que la 63 |
| 224 | Tocar un aviso y «Ver mis grupos» llevan siempre a la pantalla que corresponde | E8, con V1 | R2 | última | En el mismo commit que la 63 |
| 63 | La persona puede leer sus avisos dentro de la app | E8 | R2 | última | Escrita, sin subir (0bf4680fc, destino `-h5`): espera el permiso del usuario |
| 111 | Las fotos se guardan sin metadatos | E9 | R3 | última | Escrita en 3d6f758c5, sin subir: espera el permiso del usuario |
| 127 | Subir archivos comprueba permiso y peso antes de leer, y mantiene acotada la memoria | E9 | R3 | última | En el mismo commit que la 111 |
| 225 | El detalle de un grupo iniciado dice «En curso» y los indicadores lo cuentan | E11 y E2 | R7 en el servidor; R2 ya lo aprobó, y falta la pantalla | última, si llega | Servidor de E11 en 7bf800bba: falta R7. Pantalla de E2 en 0d7ca0e32, sin subir: espera el permiso del usuario. No frena (orquestadora) |
| 202 | Decisión del usuario del 2026-12-25 («Visuales antes de TEST»): la tanda visual está en dev, con pantallas miradas en 360/412/768, claro y o | V1; E2 (dinero en la app); E10 (webs) | R1, R2 y R6 | su propia corrida, después de la última (F1) | V1 publicada (dfc28e5fe): sacarle la carpeta de una skill. Extracto de E15 en 5999c53de. E2, local sin subir (47b098320): no compila hasta que esté la rama visual nueva. E10, local sin subir: 1b30a9b55, ya unida con #1189; pantallas en verde (879 del backoffice y 86 del portal, según E10). Ficha de tabla de E16 en 16b8adbb6: aprobada por R3. ERP de E14, mirado: va en 578fd82f1; con el visto de R6. El resto, en CONTROL-VISUAL.md. E4: nada pendiente. E8: nada pendiente |
| 228 | La pantalla de saldo no hace una llamada por grupo | E1 | R1 | última (#1192, 08e2a4599) | El visto de R1 en esa punta. Medida: de 5,05 a 0,34 segundos con 16 grupos |
| 239 | «Cambiar contraseña» funciona en la app, de punta a punta | E4 | R2 mira el ajuste; R2 y R6 ya la aprobaron en 4f0820f48 | última, junto con la 258: a787b1772, ya dentro de 88e35be31; **frena** | El visto de R2 sobre el ajuste |
| 243 | La declaración de «Verificación adicional» se envía y la pantalla dice cómo quedó | E4 | R2 y R4 | última: a787b1772, ya dentro de 88e35be31 | Los vistos sobre el ajuste |
| 7 | #977 con sucursal validada y alta de proveedor completa | E7 y T2 | R2 | ya en `dev`; depende de la 216, la 218 y la 116 | E9 la recorrió entera en local, con los 17 servicios y sobre 9acea03e6: pasa. Falta T2 sobre la 8+9 y terminarla con la 216 desplegada, con tres personas (116), y ver que la invitación llegue por correo |
| 204 | Pasos previos del pase, con freno si fallan: topics de Kafka declarados creados antes de arrancar, cuentas de servicio resincronizadas y aut | D1 y T1 | orquestadora | la guía, y la 8 | Entrar la 8 (alarmas) y repetir los frenos en el ensayo final |

## Qué las destraba

| Qué | Cuántas | Cuáles |
|---|---|---|
| Con #1189, y después el ensayo final | 1 | 204 |
| Con la última unión o la corrida chica | 18 | 209, 238, 258, 261, 262, 269, 270, 275, 276, 234, 279, 280, 228, 239, 243, 285, 296, 299 |
| Escritas, y lo primero que falta es el permiso del usuario; después, revisión y unión | 16 | 116, 65, 205, 208, 181, 120, 216, 218, 277, 215, 224, 63, 111, 127, 245, 284 |
| Con una parte que espera ese permiso | 4 | 202, 225, 7, 286 |

**Pueden entrar, sin frenar** (orquestadora): los tableros propios de E16, ya aprobados en c407d95f0 (R5, R7 y R3), en la última unión; y los anuncios de E8 (7bf190961), con revisión. Si no llegan a la última unión, van inmediatamente después de TEST.

**`test` y `dev` se movieron** el 26/12 a la 01:33 UTC: #1190 en `test` (a1cea2507) y #1191 en `dev` (bb206ad7e), con el mismo cambio. No tocan base, configuración ni contratos: el ensayo de datos sigue valiendo. **`dev` choca con la última unión** (88e35be31) en `HechosPorHttp.java`, porque la 228 acelera la misma consulta de otra forma, y en `FixturaDeBilletera.java`. Al resolverlo, no perder el arreglo de la invitación (`PrecalentamientoDelAlta.java`): lo exige «piezas».

**La última unión hoy: 26e19ad9f**, sin CI todavía. Tiene adentro 234, 258, 261, 262 (parte 1), 269, 270, 276, 279 y 280. La cuota y la 286 están afuera, como tiene que ser. La comparación (275) y el ensayo de datos dieron bien ([evidencia](./evidencia/ultima-union-26e19ad9f.txt)). F1 va a sumarle #1200, de Pablo: sobre ese commit se mira la diferencia.

**El orden** (F1, 26/12): #1189; la última unión, sin la cuota; la corrida chica; la cuota (645cae8d0) con la app de E2; la visual; la corrida completa del CI; y el pase. La cuota va aparte porque sin la app de E2 no compila, y esa app espera el sí del usuario. Si el sí llega antes, se suma encima. **Pagar la cuota con código sigue siendo obligatorio para TEST.** La comparación de ramas (275) y los vistos sobre la punta exacta van **antes** de gastar el CI de la última unión (orquestadora).

**La corrida chica**: Lleva la 261, y la 269, la 270, la 276, la 277 y la 279 si no llegaron antes, y lo que espera el sí del usuario ([lista](./ESPERA-EL-SI-DEL-USUARIO.md)). Nada más sin número de la orquestadora.

**Van a TEST sin número de condición** (orquestadora), ya aprobado y chocando con `dev`: #1047 en 3e83e1174 (R5), avisos preparados que quedaban para siempre; y 3f82db068 (E15), una entrega adelantada ya no traba la lectura de su cobertura, con el visto de R7 por mensaje a F1. #1019 no entra: lo reemplaza #1188 (condición 240), que va después de TEST. El enlace de E4 va en 945602c17, con el visto de R2. Tampoco entran #985, #1030, #1044, #1050, #1064, #1078, #1086 y #1137 (F1); los iconos de Soporte (46ba50976) sí, con el visto de R2.

**Para la tanda después de TEST, todavía sin número de condición:** cuando un cargo entra a una pantalla que no le corresponde, vuelve al Tablero sin explicación. Tiene que decir «Tu cargo no tiene acceso a esta pantalla». Cambia la guardia de todas las rutas del backoffice: no es chico (lo midió E14). Dueña: E14, o E12, que ya lo había visto (F1).

También después de TEST, en la primera tanda: la 281 (E13, con R7 y R1), el día de negocio siempre en hora de La Paz, con el CI probando el dinero con el reloj fijo de noche. R7 no encontró errores graves de dinero por la hora en TEST (F1): cuotas, mora, cierre, topes y extracto ya usan La Paz. T2 lo comprobó en vivo sobre la última unión (c6bdf535b, con la 250 y la 262).

Otras dos para después de TEST, sin número (F1): que la misma persona no pueda revisar documentos de un negocio y administrar anunciantes, con su consulta previa, `consultas/revisa-documentos-y-administra-anunciantes.sql`, probada en ensayo: tiene que salir sin personas antes de sembrarlo (E7, e9886f021, local); y las 56 pruebas de pantalla que llevan los permisos escritos a mano (E14).

De E3 y E15, también para después (F1): el archivo original del catálogo de un negocio se guarda sin limpiar, aunque ninguna ruta lo sirve; y en el extracto, un pago por QR a un negocio figura como «Compra en la tienda». De E5, para la tanda siguiente: el reclamo de una entrega (CU-162), el ticket de seguridad con ruta fija, y la 271.
