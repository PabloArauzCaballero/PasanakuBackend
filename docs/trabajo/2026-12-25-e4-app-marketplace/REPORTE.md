> **AVANCE: 41 / 41 — 100 %.**

# Reporte — La tienda de la app como un marketplace (E4)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Ramas: `claude/e4-app-marketplace-20261225` (PR #975, en `dev`) y `…-h2` (parte 2)
- Peldaño de evidencia: **TESTED**. Las pantallas se probaron contra un **doble declarado** de publicidad 3.0.0 (E3); el código que
  habla con el servidor, además, contra servicios reales levantados en local (S3 es un doble). Nada se probó en un teléfono ni en
  TEST. El diseño está mirado en capturas de prueba, no en un dispositivo.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1 | Grilla de 2/3/4 columnas (1 en teléfono con letra grande), foto cuadrada, precio primero, perezosa, páginas que se piden solas | `flutter test test/alianzas` | PASS |
| H1.S2 | Encabezado de un renglón con mensajes, guardados y compras; filtros de ubicación y precio con su atajo | ídem | PASS |
| H2.S1 | Ficha: galería, vendedor verificado, sucursales con mapa y horario, guardar, y las dos acciones siempre a la vista | ídem (`ficha_test`) | PASS |
| H2.S1.M4 | Compra protegida explicada en la ficha y en la confirmación; el botón dice el importe | `compra_test` | PASS |
| H3.S1 | Chat desde la ficha, el comercio y la compra, con el producto arriba y el primer mensaje escrito sin mandar | `flutter test test/conversaciones` | PASS |
| H4.S1 | Seguimiento por pasos, sucursal de retiro, código/QR de un solo uso y cancelación | `pedido_test` | PASS |
| H5.S1 | Contrato de E3 comparado campo por campo, dos vueltas de diseño, gates | [evidencia/contrato-e3.txt](./evidencia/contrato-e3.txt), [evidencia/regresion.txt](./evidencia/regresion.txt) | PASS |
| H6.S1.M4 | Un 201 no es una compra hecha: solo RETENIDA dice «Compra hecha»; los otros seis estados se explican | `flutter test test/alianzas/compra_test.dart` | PASS |
| H6.S1.M5 | «Guardados» aparece solo si el servidor lo ofrece; si las sucursales no cargaron, no se compra | `flutter test test/alianzas` | PASS |
| H6.S1.M2 | La app habla publicidad 4.0.0, nucleo 3.0.0 e identidad 2.7.0, comparados campo por campo | [evidencia/contrato-e3.txt](./evidencia/contrato-e3.txt) | 0 fallas |
| H6.S1.M6 | Si la app se cierra sin saber si se compró, comprar lo mismo retoma esa compra (7 días, misma persona) | `flutter test test/alianzas/compra_en_duda_test.dart` | PASS |
| H6.S1.M7 | Los botones de dos renglones tienen aire arriba y abajo | `flutter test test/goldens` y capturas a 320 px, letra 2× | PASS |
| H6.S1.M3 | Compra con segunda confirmación, código, entrega y cobro contra servicios reales, sin tocar el servidor | [evidencia/servidor-real-con-confirmacion.txt](./evidencia/servidor-real-con-confirmacion.txt) | PAGADA; debe = haber |
| H6.S1.M9 | Compra completa tocando las pantallas en Chromium contra servicios reales, y siete pantallas en tres anchos y dos temas; sin errores de consola | <https://claude.ai/artifact/Lw4ZHqWpP1MiK5DEtuVnUb> (página privada) | PASS |
| H6.S1.M10 | El aviso del servidor al abrir un chat va al medio, y el primer mensaje sugerido aparece | `flutter test test/conversaciones/widget/contexto_test.dart` | PASS |
| H6.S1.M8 | Las fotos y audios del chat se bajan con la sesión; el audio va a un temporal que se borra al cerrar | `flutter test test/conversaciones` | PASS; y contra el servicio de E5, [evidencia](./evidencia/servidor-real-con-hoja-de-e2.txt) |
| H6.S1.M1 | Toda compra pide el código con la hoja de E2; equivocarse o volver no compra ni pierde lo elegido | recorrido en Chromium: [evidencia](./evidencia/servidor-real-con-hoja-de-e2.txt) | 201 RETENIDA, después PAGADA |
| H6.S1.M11 | Volver después de un corte recupera la misma compra; una que no terminó se retoma desde su seguimiento | `retomar_compra_test` y [recorrido contra #977](./evidencia/servidor-real-retomar.txt) | PASS; una sola retención |
| H6.S1.M12 | Comprar exige la segunda confirmación por omisión, también en Coolify | `CU13CompraConfirmadaTest` (sin confirmar: `AP-CU13-12`) y `test_generar_compose.py` | PASS |
| H6.S1.M13 | La barra del audio avanza mientras suena y el archivo temporal se borra aunque se salga antes | `reproductor_test` | PASS, contra un doble del reproductor |
| H6.S1.M14 | Si el servidor todavía procesa la compra, la app lo dice, espera y reintenta sola con la misma clave | `retomar_compra_test` | PASS, contra un doble |
| H6.S1.M15 | Mientras el último intento de una compra puede estar en camino, la app no ofrece hacer otra (antes contaba desde el primero y podía terminar en dos compras) | `compra_en_duda_test` | PASS (32); las 3 pruebas nuevas fallan sin el arreglo. `evidencia/ultimo-intento.txt` |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H7.S1.M2 | TODO | El contrato del reclamo del comercio (E3). El código, H7.S1.M1, está en la rama `…-h3`, sin fusionar |

El #975 ya está en `dev` y compra sin segunda confirmación: esto tiene que entrar antes de abrir TEST a personas.

## Hallazgo confirmado
`BotonEscribirAlSocio` no se usaba en ninguna pantalla y nada llevaba a la bandeja, aunque las rutas del chat ya estaban
enchufadas. El servidor ya devolvía `publicacionOrigenId` y la app lo ignoraba. No hizo falta pedirle rutas a E2.

## Vueltas de diseño
| Vuelta | Hallazgo | Gravedad | Corrección |
|---|---|---|---|
| 1 | En la confirmación, el botón con el importe quedaba bajo el pliegue | P1 | Hoja compacta: sin horarios y la retención en un párrafo |
| 1 | Con letra grande, las acciones de la ficha se iban al final | P1 | Barra siempre fija; el mensaje pasa a ícono con nombre |
| 1 | En tableta la foto escondía el precio | P2 | Dos columnas desde 600 dp |
| 1 | Etiqueta del buscador en renglón propio; chips de 64 y 48; fondos de foto distintos; sucursales sin señal de elegibles | P2 | Corregidos |
| 2 | En el comercio, la tarjeta de estadísticas enterraba las ofertas | P2 | Vistas Ofertas / Retiro / Opiniones y resumen en la cabecera |
| 2 | La atribución del mapa lo tapaba con letra al doble | P2 | Su letra llega hasta 1,3× |

Rúbrica `ui-quality-review` (autoevaluación): 15/16, con 2 en jerarquía, consistencia, contraste y estados.

## Defectos propios que encontraron las pruebas (corregidos)
1. Abrir la ficha desde el chat con `push` rompía el navegador (llaves duplicadas): ahora es `go`. Prueba con el enrutador real.
2. «Enviar mensaje» quedaba girando para siempre al volver a la ficha.
3. Un cursor repetido, o una página con solo repetidos, dejaba el pie girando.
4. La consulta periódica del código podía tapar la pantalla con un error por un corte de un segundo.

La prueba en Chromium encontró que, con el servidor real, el primer mensaje sugerido no aparecía nunca y un aviso del servidor se veía
como escrito por la persona. Pasa en el #975; se corrige acá (H6.S1.M10).

En la lectura previa de la segunda parte, R2 encontró que un fallo ajeno a la compra (el destino o el código) borraba una compra en duda y
podía duplicarla, y que tres rechazos no soltaban la clave al juntar con E2. Corregido, con una prueba por caso.

R2 encontró además que una compra RECHAZADA, repetida con la misma clave, se mostraba como hecha (corregido, H6.S1.M4).

El recorrido con la hoja real encontró un defecto que el doble tapaba: si se cortaba la respuesta y la persona salía, al volver el
servidor respondía 409 `AP-CU00-01`, porque la confirmación nueva cambiaba el pedido. E3 lo corrigió en #977: ahora devuelve la misma
compra. La app conserva la clave y nunca la cambia sola (H6.S1.M11).

Al cancelar, «Mis compras» se actualiza ante cualquier respuesta del servidor (T2), y las casillas del código entran en 320 px.

## Dinero (regla 91.6)
1. **Asientos** (los genera el servidor; compra de 45,00 con una comisión sintética de 3,33 %): debe 45,00 a la persona; haber 43,50
   al comercio y 1,50 a ingresos. Dos compras: 90,00 = 90,00, y ningún asiento descuadrado en el mayor.
2. **Idempotencia:** un doble toque manda **una** compra; tras un 503, comprar y cancelar reusan la **misma** clave
   (`compra_test`, `pedido_test`). Contra el servidor de `dev`, con la política de E3: la misma clave dos veces, una compra. El código de entrega va sin clave a propósito: el contrato la rechaza.
3. **Cuadre:** en el recorrido real, 600 = 520 disponible + 80 retenido; después del pago, 555 = 60 + 495. Es el saldo de la
   cuenta, no el mayor.
4. **Reversa:** la cancelación se prueba en su lado de la app; el contra-asiento es del servidor.
5. **Redondeo:** 1,4985 → 1,50 en el servidor, y el resto va al comercio. En la app, ningún importe pasa por `double` ni se calcula en la app.

## Seguridad y privacidad (regla 90.6)
| Amenaza | Control | Prueba |
|---|---|---|
| La posición exacta de la persona viaja en una dirección | `zona_de_busqueda.dart` redondea a 2 decimales antes de guardarla | `lectura_test`, `guardados_test` |
| El código de entrega (libera plata) queda en un registro | Vive en memoria mientras la hoja está abierta; `toString` lo oculta; no va en la dirección | `lectura_test`, `pedido_test` |
| Una imagen con `http`, `file:` u otro sitio disfrazado | `direccionDeImagen` acepta solo rutas del gateway y `https` | `lectura_test` |

La autorización por objeto (otra persona, otra compra) es del servidor: acá no se prueba.
Riesgo residual: una captura de pantalla del código sigue siendo posible; vence a los 10 minutos.

## Evidencia
- Capturas (18 escenas × 3 anchos × 2 temas, más 320 px con letra al doble), en una página privada de la cuenta del usuario:
  <https://claude.ai/artifact/JHXrRbuRTCHFR13osx1USA>. Se regeneran con `yarn workspace @aportaya/movil test:capturas`.
- [evidencia/regresion.txt](./evidencia/regresion.txt) · [evidencia/contrato-e3.txt](./evidencia/contrato-e3.txt)

## No cubierto
- En Chromium la sesión ya estaba abierta. Corrieron 5 de los 17 servicios. A 820 px la
  versión web usa su marco de teléfono: la tableta nativa solo está en capturas con el doble.
- El reproductor de audio en Android e iOS: sonó en la versión web. Fotos y audios necesitan la rama
  `claude/e5-soporte-20261225-h2`: ese PR tiene que entrar antes que este.
- El chat en vivo: el servidor respondía 500 al emitir el boleto; lo corrige E5.
- El cierre solo, a los 8 días, de una compra pendiente que nadie retoma: lo dice E3, no se vio.
- Teléfono, TalkBack/VoiceOver, GPS, escaneo del QR por el portal del socio (E3) y teselas reales del mapa.
- Fluidez al desplazar con fotos reales (`--profile`); se midió que la lista es perezosa, no los cuadros por segundo.
- E2E (`integration_test`, patrol).

## Desvíos del plan
Están en «Cambios al plan» del PLAN: dos cambios chicos en `packages/diseno_flutter`, y no se ofrece elegir ciudad.

## Riesgos residuales y deuda
- Orden de despliegue: base, identidad 2.7.0, nucleo 3.0.0, publicidad 4.0.0 y recién entonces la app. Con un servidor anterior no se compra.
- Con una compra en duda, elegir otra sucursal u otro precio avisa. «Hacer otra compra» es a propósito: puede terminar con las dos.
- Una compra sin terminar se retoma solo desde el teléfono que la hizo. Si no, el servidor la cierra a los 8 días (lo dice E3).
- Del servidor, visto acá: tres respuestas 503 seguidas de publicidad (tres fotos con el almacén caído alcanzan) hacen que el gateway
  saque de servicio toda la tienda por un rato, compras incluidas. Avisado a la orquestadora y a E3.
- La lista de códigos que dicen «la compra no se hizo» es cerrada (`compra_en_duda.dart`): un código nuevo del servidor hay que sumarlo.
- El relleno del `Boton` es compartido: cambió cuatro imágenes de referencia de Grupos y Perfil con letra grande; se miraron las cuatro.
- Con un servidor sin 3.0.0 la app funciona: no ofrece guardar ni código, y la entrega se acuerda por mensaje. El
  filtro de ubicación detecta que el servidor lo ignoró y dice que todavía no está disponible (`guardados_test`); la
  entrada a «Guardados» no aparece. Conviene desplegar primero el servidor.
- Los campos nuevos se leen a mano (`dominio/lectura_de_la_tienda.dart`) hasta que 3.0.0 llegue a `dev` y se regenere el cliente.
- P3, preexistente, en `CarruselDeCategorias`: con letra al doble, «Tecnología» se corta en dos renglones.
- El contrato no tiene «ver una compra»: una compra vieja se busca página por página.
- Las teselas públicas de OpenStreetMap no garantizan servicio si crece el uso.

## Decisiones y ambigüedades
| # | Pregunta | Supuesto tomado | A quién |
|---|---|---|---|
| A1 | ¿Quién confirma la entrega? | El negocio, con el código que le muestra quien compró | Usuario |
| A2 | ¿Alcanza con buscar a ~1 km de precisión? | Sí, por privacidad | Usuario |
| A3 | ¿Se cancela en cualquier momento mientras está apartada? | Sí, sin costo | Usuario |
| A4 | ¿Se puede comprar sin sucursal? | Sí: se acuerda por mensaje | Usuario |
| A5 | El plazo de 7 días, ¿es definitivo? | Sí; es la decisión del 2026-12-04 | Usuario |
| A6 | El comercio reclama porque no le muestran el código, ¿y si la persona no responde? | La plata sigue apartada y decide soporte (decisión del usuario, transmitida por la orquestadora). Plazo de 3 días hábiles, configurable: supuesto de la orquestadora. La pantalla espera el contrato de E3 | Usuario |

## Cierre del 2026-12-30

H7 (el reclamo del comercio visto por quien compró) quedó sobre el contrato publicado de publicidad 5.14.0 y recorrido con
servicios reales. Esto reemplaza lo que dicen arriba «A medias» y «Pendiente», que son del 2026-12-25. Detalle y salidas: [`../2026-12-30-cien-por-ciento/compras/REPORTE.md`](../2026-12-30-cien-por-ciento/compras/REPORTE.md).
