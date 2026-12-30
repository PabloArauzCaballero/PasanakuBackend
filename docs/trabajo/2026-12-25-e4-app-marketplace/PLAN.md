# Plan — La tienda de la app como un marketplace (E4)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`apps/movil`) · Predecesor: `2026-12-05-marketplace-socios` (olas 1 y 3)
- Rama: `claude/e4-app-marketplace-20261225` · Orquestadora: sesión del 2026-12-25 · Servidor: E3 (`claude/e3-marketplace-servidor-20261225`)
- Resultado observable: en el teléfono, la pestaña «Tienda» muestra una grilla de dos columnas con foto cuadrada y precio
  primero; desde la ficha la persona ve las fotos, el vendedor y sus sucursales, le escribe con el producto como contexto o
  compra con saldo; y en «Mis compras» sigue el pedido, ve dónde y con qué código retirar, y puede cancelar.
- Kill-test: abrir la tienda a 360×800 con 6 ofertas y no ver dos fotos lado a lado, o abrir una ficha y no poder escribirle
  al vendedor.

## Alcance
- IN: `apps/movil/lib/pantallas/alianzas`, `apps/movil/lib/pantallas/conversaciones`, sus pruebas, goldens y capturas.
- OUT: `lib/navegacion` y `pantallas/billetera` (E2), `pantallas/soporte` (E5), `servicios/*` y `apps/portal-socios` (E3),
  `packages/diseno_flutter` (salvo un parámetro opcional, ver «Cambios al plan»), ramas `dev`/`test`/`main`, servidor de TEST.
- Decisiones del usuario (dadas): solo venden negocios verificados; la compra queda retenida hasta confirmar la entrega.

## Hechos (con ruta)
| Hecho | Dónde |
|---|---|
| Una columna en teléfono, foto 16:9, intro de dos renglones, título antes que precio | `alianzas/grilla_de_publicaciones.dart` (`columnasPara`), `imagen_de_la_oferta.dart`, `pantalla_tienda.dart` |
| La grilla no es perezosa: `Column` con todas las filas dentro de un `SliverChildListDelegate` | `grilla_de_publicaciones.dart` |
| `BotonEscribirAlSocio` no se usa en ninguna pantalla (solo en su prueba). **Confirmado** | `git grep BotonEscribirAlSocio` |
| Las rutas `/conversaciones…` ya están enchufadas en el enrutador, pero ninguna pantalla de la app lleva a la bandeja | `navegacion/rutas.dart`, `git grep "'/conversaciones'"` |
| El servidor del chat ya recibe `publicacionId` y devuelve `publicacionOrigenId`; la app lo ignora | `conversaciones.yaml` (`Conversacion`), `conversaciones/dominio/lectura_json.dart` |
| `POST /publicidad/compras/{id}/cancelacion` existe y la app no lo llama | `publicidad.yaml` (`cancelarCompra`, AP-CU139-06) |
| Confirma la entrega **el negocio**, no quien compra; vence a los 7 días y la plata vuelve sola | `publicidad.yaml` (`confirmarEntregaDeCompra`) |
| El contrato 2.0.0 de `dev` no tiene fotos múltiples, sucursales, distancia, guardados ni código; el 3.0.0 de E3 sí | `publicidad.yaml` en las dos ramas |

## Estándares y fuentes oficiales, y qué cambió en el diseño
| Fuente | Qué dice | Qué cambió |
|---|---|---|
| [WCAG 2.2 · 2.5.8 Target Size (Minimum)](https://www.w3.org/WAI/WCAG22/Understanding/target-size-minimum.html) | ≥ 24×24 px; 44 en el nivel reforzado | Guardar, chips y puntos de la galería usan `Tactil.minimo` (48) |
| [WCAG · 1.4.10 Reflow](https://www.w3.org/WAI/WCAG21/Understanding/reflow.html) | Sin pérdida ni desplazamiento en dos ejes a 320 px | Con letra > 1,3× el teléfono pasa a **una** columna; se prueba a 320 px y 2× |
| [Android · window size classes](https://developer.android.com/develop/adaptive-apps/guides/use-window-size-classes) | Compacto < 600, medio 600–839, expandido ≥ 840 dp | Los cortes de la grilla: 2 / 3 / 4 columnas (antes 600 y 1000) |
| [Flutter · `Image.network`](https://api.flutter.dev/flutter/widgets/Image/Image.network.html) | `cacheWidth` decodifica al tamaño pedido y baja la memoria del caché; en web se ignora | Cada foto se decodifica al ancho que ocupa en pantalla |
| [OSMF · Tile Usage Policy](https://operations.osmfoundation.org/policies/tiles/) | Agente identificable, atribución, sin descarga masiva | Se reusa `MapaOsm` (ya cumple); **un** mapa por ficha y no uno por sucursal |
| [OCDE · Consumer Protection in E-commerce (2016)](https://legalinstruments.oecd.org/public/doc/336/body-text.en.html) | Protección transparente y no menor que fuera de internet | La retención se explica **antes** de comprar, paso a paso, y el botón final dice el importe |
| [Ley 453 de Bolivia, art. 13](https://www.lexivox.org/norms/BO-L-N453.html) | Información fidedigna, veraz, completa y oportuna | No se muestra «cerca», distancia ni sucursal que el servidor no haya dado; un dato ausente se dice |
| [ISO 32122:2025](https://www.iso.org/standard/84834.html) (solo ficha y resúmenes públicos; norma paga, no leída entera) | La resolución en línea empieza por la negociación entre las partes | «Escribirle al comercio» está en la ficha, en el perfil y en cada compra |

Límite declarado: de la OCDE y la política de OSM leí los extractos que devolvió la búsqueda, no el documento entero.

## Skills leídas
`pasanaku-diseno`, `pasanaku-app-movil-ux`, `pasanaku-movimiento`, `pasanaku-ui-componentes`, `flutter-development`,
`flutter-testing`, `frontend-ux-states`, `mobile-ux-design`, `ui-quality-review`, `visual-proof`, `fintech-ux`.

## Dobles declarados (regla 65)
Lo que falta en el contrato se lee con un puerto propio (`dominio/`), tolerante a la ausencia: sin el dato, la app **no lo
inventa**, oculta o explica. Las pruebas usan respuestas sintéticas en tres niveles: correcto, límite (campo ausente, lista
vacía, 501/404) e inválido (coordenada imposible, código en una compra cerrada, 500).

## H1 — Tienda en grilla
**CA:** Dado un teléfono de 360 dp, cuando abro la tienda con ofertas, entonces veo dos columnas con foto cuadrada y precio
primero, y buscador, categorías y filtros sin tener que desplazar.
**DoD:** `flutter test test/alianzas` y goldens en verde; capturas en tres anchos y dos temas miradas.
**Estado:** HECHO

### H1.S1 — Grilla y tarjeta
**CA:** 2/3/4 columnas por ancho; perezosa. **DoD:** `flutter test test/alianzas/grilla_test.dart`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Columnas por ancho y tamaño de letra | 320–599→2, 600→3, 840→4; letra 2×→1 en teléfono | `flutter test test/alianzas/grilla_test.dart` | HECHO |
| H1.S1.M2 | Tarjeta: foto cuadrada, precio, título, distancia o lugar | El precio está encima del título y la foto es 1:1 | ídem | HECHO |
| H1.S1.M3 | Grilla perezosa con carga automática de la página siguiente | Al llegar al final pide la página; un fallo conserva lo cargado y ofrece reintentar | `flutter test test/alianzas/tienda_test.dart` | HECHO |
| H1.S1.M4 | Foto progresiva: hueco estable, decodificada al ancho, con respaldo | El alto no cambia al cargar; sin imagen se ve el respaldo | `flutter test test/alianzas/fotos_test.dart` | HECHO |

### H1.S2 — Encabezado y filtros
**CA:** buscador, ubicación, categoría y precio al alcance. **DoD:** `flutter test test/alianzas/tienda_filtros_test.dart`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Encabezado compacto con mensajes, guardados y mis compras | Sin párrafo de introducción; tres accesos con nombre accesible | `flutter test test/alianzas/tienda_test.dart` | HECHO |
| H1.S2.M2 | Fila de filtros deslizable con «Precio» propio | Precio se cambia en dos toques; vuelve al subir | `flutter test test/alianzas/tienda_filtros_test.dart` | HECHO |
| H1.S2.M3 | Filtro de ubicación | Manda la posición redondeada; sin permiso ofrece elegir ciudad o dice por qué | `flutter test test/alianzas/guardados_test.dart` | HECHO |

## H2 — Ficha de la oferta
**CA:** Dada una oferta, cuando la abro, entonces puedo ver sus fotos, quién vende, dónde retirar, y escribir o comprar sin desplazar.
**DoD:** `flutter test test/alianzas/ficha_test.dart`. **Estado:** HECHO

### H2.S1 — Contenido y acciones
**CA:** ídem hito. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Galería deslizable con contador y botones | Se pasa de foto con el dedo y con botón; el lector dice «Foto 2 de 3» | `flutter test test/alianzas/ficha_test.dart` | HECHO |
| H2.S1.M2 | Tarjeta del vendedor con enlace a su perfil | Tocarla abre su página | ídem | HECHO |
| H2.S1.M3 | Barra fija «Enviar mensaje» y «Comprar con saldo» | Las dos visibles sin desplazar a 360×640 | ídem | HECHO |
| H2.S1.M4 | Compra protegida: explicación antes y dentro de la confirmación | Dice que la plata queda apartada, cuándo se paga y cuándo vuelve; el botón dice el importe | `flutter test test/alianzas/compra_test.dart` | HECHO |
| H2.S1.M5 | Sucursales con mapa y horario | Lista, un mapa, horario de hoy; sin sucursales lo dice | `flutter test test/alianzas/ficha_test.dart` | HECHO |
| H2.S1.M6 | Guardar una oferta y lista de guardados | Se marca al tocar y se revierte si falla | `flutter test test/alianzas/guardados_test.dart` | HECHO |

## H3 — Chat con el vendedor
**CA:** Dada una ficha, cuando toco «Enviar mensaje», entonces se abre el hilo con ese producto arriba y un primer mensaje sugerido sin enviar.
**DoD:** `flutter test test/conversaciones test/alianzas`. **Estado:** HECHO

### H3.S1 — Conexión
**CA:** ídem hito. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Botón en la ficha, el perfil y la compra | Inicia con `publicacionId` y navega al hilo | `flutter test test/alianzas/ficha_test.dart` | HECHO |
| H3.S1.M2 | Primer mensaje sugerido, editable | Queda en el borrador si estaba vacío; nunca se manda solo ni pisa lo escrito | `flutter test test/conversaciones/widget/contexto_test.dart` | HECHO |
| H3.S1.M3 | Producto como contexto arriba del hilo | Foto, precio y título; tocarlo vuelve a la ficha | ídem | HECHO |
| H3.S1.M4 | Bandeja desde la tienda con no leídos | El botón lleva a `/conversaciones` y dice cuántos hay | `flutter test test/alianzas/guardados_test.dart` | HECHO |

## H4 — Mis compras
**CA:** Dada una compra retenida, cuando la abro, entonces veo en qué está, dónde y con qué código retirarla, y puedo cancelarla.
**DoD:** `flutter test test/alianzas/pedido_test.dart`. **Estado:** HECHO

### H4.S1 — Pedido
**CA:** ídem hito. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Lista con foto y estado, y detalle del pedido por pasos | Cada estado del contrato tiene su texto | `flutter test test/alianzas/pedido_test.dart` | HECHO |
| H4.S1.M2 | Cancelar con confirmación e idempotencia | Dos toques, un pedido; el reintento tras un corte reusa la clave | `flutter test test/alianzas/pedido_test.dart` | HECHO |
| H4.S1.M3 | Código y QR de retiro, y sucursal | Solo en una compra retenida; nunca en logs ni URL | `flutter test test/alianzas/pedido_test.dart` | HECHO |

## H5 — Calidad y cierre
**CA:** gates en verde y dos vueltas de diseño registradas. **DoD:** abajo. **Estado:** HECHO

### H5.S1 — Gates
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Contrato de E3 integrado (o doble declarado) | Los nombres de campo coinciden con su YAML | `git diff` contra su rama + pruebas | HECHO |
| H5.S1.M2 | Dos vueltas de diseño con capturas miradas | Hallazgos y correcciones en el REPORTE | capturas × 3 anchos × 2 temas | HECHO |
| H5.S1.M3 | Formato, análisis, reglas propias, a11y, regresión y goldens | Todo en 0 | `yarn workspace @aportaya/movil lint typecheck test:front test:a11y test:goldens` | HECHO |
| H5.S1.M4 | REPORTE y PR a `dev` sin fusionar | PR abierto con capturas enlazadas | URL del PR | HECHO |

## H6 — Compra confirmada y servidor real (agregado el 2026-12-25, después de abrir el PR #975)
**CA:** Dada una compra, cuando toco «Comprar», entonces la app pide siempre una segunda confirmación; y el recorrido completo
anda contra el servidor de E3.
**DoD:** pruebas dirigidas y el recorrido con su salida en `evidencia/`. **Estado:** HECHO (todas sus filas; `flutter test test/alianzas` en verde el 2026-12-30)

Origen: decisión del usuario del 2026-12-25 (toda compra pide segunda confirmación, sin importar el monto), transmitida por la
orquestadora; la renumeración del contrato de E3; y la revisión de R2 sobre el PR #975. M4 y M5 entran en el #975; el resto, en
un PR aparte.

### H6.S1 — Cierre
**CA:** ídem hito. **DoD:** ídem. **Estado:** HECHO

Mientras faltaban las piezas de otros se trabaja contra dobles del contrato en tres niveles (regla 65): correcto, límite e inválido.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H6.S1.M1 | Segunda confirmación al comprar, con el componente común de E2 | Cancelar, equivocarse o que venza no compra ni pierde lo elegido | `flutter test test/alianzas/compra_test.dart` | HECHO |
| H6.S1.M2 | Adaptar a publicidad 4.0.0 (CU-167/168/169 y sus errores) | Ningún `AP-CU160/161/162` en la app; campos comparados con el YAML 4.0.0 | `git grep AP-CU16` + `evidencia/contrato-e3.txt` | HECHO |
| H6.S1.M3 | Recorrido de compra, chat y entrega contra el servidor real | La compra llega a PAGADA con el código | recorrido con su salida en `evidencia/` | HECHO |
| H6.S1.M4 | Un 201 no es una compra hecha: se mira su estado (R2, P1) | Solo RETENIDA dice «Compra hecha»; una prueba por estado | `flutter test test/alianzas/compra_test.dart` | HECHO |
| H6.S1.M5 | «Guardados» solo si el servidor lo ofrece; sin sucursales cargadas no se compra (R2, P2) | Sin botón contra 2.0.0; con 500 en sucursales no sale el pedido | `flutter test test/alianzas` | HECHO |
| H6.S1.M6 | La clave de la compra sobrevive a cerrar la app (R2, P2) | Reabrir y comprar lo mismo retoma la compra | prueba con el almacén seguro | HECHO |
| H6.S1.M7 | Los botones de dos renglones no tocan el borde con letra al doble (R2, P3) | Mirado a 320 px, letra 2× | capturas | HECHO |
| H6.S1.M8 | Las fotos y audios del chat se bajan por el servidor, no por un enlace al almacén (pedido de E5) | Se ven con el almacén inaccesible desde el teléfono | `flutter test test/conversaciones` | HECHO |
| H6.S1.M9 | Las pantallas contra el servidor real, en Chromium, tres anchos y dos temas | Las siete pantallas miradas en las seis combinaciones | página privada con las capturas, enlazada en el REPORTE | HECHO |
| H6.S1.M10 | El aviso que deja el servidor al abrir un chat no es un mensaje de la persona | El mensaje sugerido aparece; el aviso va al medio | `flutter test test/conversaciones/widget/contexto_test.dart` | HECHO |
| H6.S1.M11 | Volver después de un corte recupera ESA compra, no hace otra ni queda trabada (recorrido real, R2, R5) | Misma clave siempre; otra solo tras ver «Mis compras» o con «Hacer otra compra» | `flutter test test/alianzas/retomar_compra_test.dart` y recorrido real contra #977 | HECHO |
| H6.S1.M12 | Apagar la convivencia que deja comprar sin confirmación (pedido de la orquestadora; necesita #977 en `dev`) | Con la configuración por omisión, comprar sin evidencia se rechaza | prueba de nucleo sin evidencia, más `generar_compose.py` sin deriva | HECHO |
| H6.S1.M13 | El audio avanza mientras suena y no deja archivos (R5) | La posición cambia sin cambiar de fase; irse mientras se guarda no deja nada | `flutter test test/conversaciones/unidad/reproductor_test.dart` | HECHO |
| H6.S1.M14 | «Se está procesando» no es un error (E3): espera y reintenta sola con la misma clave | 409 `AP-CU00-02` se reintenta hasta algo más de un minuto; si no termina, lo dice | `flutter test test/alianzas/retomar_compra_test.dart` | HECHO |
| H6.S1.M15 | El minuto de «puede estar viajando» cuenta desde el último intento, no desde el primero (R5, P2) | Con un reintento reciente no se ofrece otra compra, aunque la primera vez haya sido hace rato; los 7 días siguen contando desde la primera | `flutter test test/alianzas/compra_en_duda_test.dart`: rojo sin el arreglo, verde con él | HECHO |

Dependen de: E2 (componente), E1 (contrato de la confirmación para la compra) y E3 (4.0.0 con la numeración nueva).

## H7 — El comercio reclama una entrega sin código (agregado el 2026-12-25)
**CA:** Dada una compra con un reclamo, cuando la abro, entonces veo en qué está, hasta cuándo puedo contar qué pasó y que mi plata
sigue apartada; y puedo responder una vez.
**DoD:** pruebas dirigidas, capturas miradas y recorrido con el servidor. **Estado:** HECHO (2026-12-30, rama `claude/cien-compras-20261230`).

### H7.S1 — Lo que ve quien compró
**CA:** ídem hito. **DoD:** ídem. **Estado:** HECHO. Primero se trabajó contra un doble de la forma acordada con E3, en tres niveles
(regla 65): correcto, límite e inválido.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H7.S1.M1 | Aviso, «No la recibí» y estados del reclamo | Sin cancelar ni promesa de devolución mientras hay reclamo | `flutter test test/alianzas/reclamo_test.dart` | HECHO (2026-12-30: `flutter test test/alianzas/reclamo_test.dart` en verde sobre el contrato 5.14.0; `apps/movil/lib/pantallas/alianzas/aviso_del_reclamo.dart:18`; `evidencia/cien-reclamo.txt`) |
| H7.S1.M2 | Comparar con el contrato publicado y recorrerlo con el servidor | 0 diferencias; la respuesta llega a soporte | `evidencia/contrato-e3.txt` y recorrido | HECHO (2026-12-30: publicidad 5.14.0 publica `MiCompra.reclamo` y `responderReclamoDeEntrega` (`RutasDeComprasAAliados.java:152`); la app usa esos proveedores contra servicios reales y la respuesta llega a soporte; `../2026-12-30-cien-por-ciento/compras/evidencia/recorrido_reclamo.txt` 41/41; comparación campo por campo contra 5.14.0 en `evidencia/contrato-e3.txt`, 0 diferencias) |

Este hito vivió en la rama `…-h3`; el 2026-12-30 se trajo a `claude/cien-compras-20261230` sobre el contrato ya publicado.

## Ambigüedades registradas
| # | Pregunta | Supuesto | A quién |
|---|---|---|---|
| A1 | ¿Quién confirma la entrega? El contrato 3.0.0 dice: el negocio, con el código que le muestra quien compró | Así se explica en la ficha, en la compra y en el seguimiento | Usuario / E3 |
| A2 | ¿Precisión de la ubicación que se manda? | Redondeada a ~1 km (regla 90.2; el contrato 3.0.0 exige lo mismo) | Usuario |
| A4 | Una compra sin sucursal, ¿se permite? | Sí: la entrega se acuerda por mensaje (es la decisión D2 de E3) | Usuario |
| A3 | ¿Se puede cancelar en cualquier momento mientras está retenida? | Sí, es lo que hace `cancelarCompra` | Usuario |

## Cambios al plan
- `packages/diseno_flutter/lib/moviles/hoja_de_confirmacion.dart`: se suma `textoCancelar` (opcional, por omisión «Cancelar»).
  En la hoja que cancela una compra, dos botones «Cancelar compra» y «Cancelar» dicen lo mismo con efectos opuestos.

- `packages/diseno_flutter/lib/atomos/chip_elegible.dart`: el chip con «quitar» medía 64 dp y sus vecinos 48. Su único
  uso con cierre es la tienda. Golden del catálogo regenerado y mirado.
- H1.S1.M2: la tarjeta deja de tener el enlace al comercio (dos destinos en 160 dp); se llega desde la ficha.
- H1.S2.M3: no se ofrece elegir ciudad: el contrato filtra por punto y radio. Sin permiso, se toca el mapa.
- H2.S1.M3 y H3.S1.M3: ver «Defectos propios» en el REPORTE (el pie que se iba con letra grande, `push` sobre el shell).

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El contrato de E3 llega tarde o distinto | Reescribir lecturas | Un solo archivo de lectura por recurso, pruebas en tres niveles |
| Goldens compartidos (tienda) | Diff visual grande | Regenerar solo los de `alianzas`/`conversaciones` y mirarlos |
