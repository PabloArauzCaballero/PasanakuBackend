> **AVANCE: 24 / 27 — 88,9 %.**

# Reporte — La tienda de la app como un marketplace (E4)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225` · PR #975
- Peldaño de evidencia: **TESTED**, contra un **doble declarado** de publicidad 3.0.0 (E3). Nada se probó contra un servidor
  real, un teléfono ni TEST. El diseño está mirado en capturas de prueba, no en un dispositivo.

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

## A medias
Ninguna.

## Pendiente
Aparecieron después de abrir el PR #975 y van en un PR aparte. **Hasta que esté H6.S1.M1, la app compra sin la segunda
confirmación que decidió el usuario** (igual que hoy en `dev`).

| ID | Estado | Qué lo destraba |
|---|---|---|
| H6.S1.M1 Segunda confirmación al comprar | TODO | Componente común de E2 y contrato de E1 para la compra |
| H6.S1.M2 Adaptar a publicidad 4.0.0 | TODO | E3 sube el contrato renumerado |
| H6.S1.M3 Recorrido contra el servidor real | TODO | Lo anterior, y levantar el stack local |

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

## Dinero (regla 91.6)
1. **Asientos:** no aplica; la app no asienta. Los genera el servidor.
2. **Idempotencia:** un doble toque manda **una** compra; tras un 503, comprar y cancelar reusan la **misma** clave
   (`compra_test`, `pedido_test`). El código de entrega va sin clave a propósito: el contrato la rechaza.
3. **Cuadre:** no aplica. Después de comprar o cancelar se vuelve a pedir el saldo.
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
- El servidor de E3 real: al cierre publicó contrato y modelo, no se ejercitó ninguna operación.
- Teléfono, TalkBack/VoiceOver, GPS, escaneo del QR por el portal del socio (E3) y teselas reales del mapa.
- Fluidez al desplazar con fotos reales (`--profile`); se midió que la lista es perezosa, no los cuadros por segundo.
- E2E (`integration_test`, patrol).

## Desvíos del plan
Están en «Cambios al plan» del PLAN: dos cambios chicos en `packages/diseno_flutter`, y no se ofrece elegir ciudad.

## Riesgos residuales y deuda
- Con un servidor sin 3.0.0 la app funciona: no ofrece guardar ni código, y la entrega se acuerda por mensaje. El
  filtro de ubicación detecta que el servidor lo ignoró y dice que todavía no está disponible (`guardados_test`); la
  pantalla «Guardados» muestra un error. Conviene desplegar primero el servidor.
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
