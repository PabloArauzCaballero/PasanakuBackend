> **AVANCE: 29 / 31 — 93,5 %.**

# Reporte — La tienda de la app como un marketplace (E4)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225` · PR #975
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

## A medias
### H6.S1.M3 — Recorrido contra el servidor real
- **Qué anda:** el código Dart de la app, sin pantallas, contra servicios reales. En la rama de E3 (publicidad 3.0.0): listar, distancia,
  guardar, sucursales, comprar, código, cancelar y mensaje al comercio.
- **Qué no anda, y es del servidor:** (1) en `dev`, comprar da 500: la política de fila de `compra_a_aliado` no admite a quien
  compra; E3 lo corrige en su rama. (2) Con el código correcto la compra queda en PAGO_FALLIDO y **el comercio no cobra**: `tarifas`
  exige `BILLETERA_OPERAR` al token de servicio, y nucleo le manda una `Idempotency-Key` que no es UUID.
- **Qué falta exactamente:** que esos arreglos entren, y repetir el recorrido sin tocar el servidor. Con los dos últimos aplicados
  solo en una copia descartable, la compra llega a PAGADA y la app lo muestra.
- **Dónde quedó:** [servidor-real-dev.txt](./evidencia/servidor-real-dev.txt), [servidor-real-e3.txt](./evidencia/servidor-real-e3.txt)
  y los pasos para repetirlo en [servidor-real/LEEME.md](./evidencia/servidor-real/LEEME.md).

### H6.S1.M1 — Segunda confirmación al comprar
- **Qué anda:** toda compra pide el destino a nucleo, la confirmación, y viaja con su evidencia y la misma clave. Arrepentirse no
  compra ni pierde lo elegido. Probado contra un doble del componente (regla 65: correcto, límite e inválido).
- **Qué no anda:** no hay componente real enchufado: sin él, `confirmacionDeCompraProvider` falla cerrado y no se compra.
- **Qué falta exactamente:** que E2 publique `confirmarOperacion`, enchufarlo y repetir el recorrido con un código real.
- **Dónde quedó:** en la rama de la parte 2; compila y sus pruebas pasan. **No se puede publicar sin ese componente.**

## Pendiente
Ninguna microtarea sin empezar. El #975, que entra antes, compra sin segunda confirmación, igual que `dev`: tiene que cerrarse
antes de TEST. El 409 «en proceso» que soltaba la clave ya lo corrigió E2 en su rama.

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

R2 encontró además que una compra RECHAZADA, repetida con la misma clave, se mostraba como hecha (corregido, H6.S1.M4).

## Dinero (regla 91.6)
1. **Asientos:** no aplica; la app no asienta. Los genera el servidor, y no se copiaron en el recorrido real.
2. **Idempotencia:** un doble toque manda **una** compra; tras un 503, comprar y cancelar reusan la **misma** clave
   (`compra_test`, `pedido_test`). Contra el servidor de `dev`, con la política de E3: la misma clave dos veces, una compra. El código de entrega va sin clave a propósito: el contrato la rechaza.
3. **Cuadre:** en el recorrido real, 600 = 520 disponible + 80 retenido; después del pago, 555 = 60 + 495. Es el saldo de la
   cuenta, no el mayor.
4. **Reversa:** la cancelación se prueba en su lado de la app; el contra-asiento es del servidor.
5. **Redondeo:** ningún importe pasa por `double` ni se calcula en la app.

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
- Las pantallas contra un servidor real: el recorrido real usa el código de la app sin interfaz, con 5 de los 17 servicios.
- Si una compra que quedó en PAGO_FALLIDO se recupera después de arreglar el servidor.
- Teléfono, TalkBack/VoiceOver, GPS, escaneo del QR por el portal del socio (E3) y teselas reales del mapa.
- Fluidez al desplazar con fotos reales (`--profile`); se midió que la lista es perezosa, no los cuadros por segundo.
- E2E (`integration_test`, patrol).

## Desvíos del plan
Están en «Cambios al plan» del PLAN: dos cambios chicos en `packages/diseno_flutter`, y no se ofrece elegir ciudad.

## Riesgos residuales y deuda
- Orden de despliegue: base, identidad 2.7.0, nucleo 3.0.0, publicidad 4.0.0 y recién entonces la app. Con un servidor anterior no se compra.
- Si una compra quedó en duda y la persona elige otra sucursal, es otra compra: puede terminar con las dos.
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
