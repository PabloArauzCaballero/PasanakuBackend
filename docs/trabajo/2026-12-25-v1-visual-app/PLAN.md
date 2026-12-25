# Plan — V1: base visual común y pantallas de tienda, compras, chat y permiso de avisos

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-25-visual-impeccable` (encargo), rama `claude/e4-app-marketplace-20261225-h12` (5112544c0)
- Resultado observable: quien usa la app en el celular distingue cada tarjeta, categoría, producto y control de un vistazo, y encuentra el paso siguiente dentro de lo que está mirando.
- Kill-test: abrir la tienda a 360 dp con los dibujos y las fotos caídos; si dos categorías distintas muestran el mismo icono, o un producto sin foto no se distingue del fondo, no está hecho.

## Alcance
- IN: `packages/diseno_flutter`; `apps/movil/lib/pantallas/{alianzas,conversaciones,notificaciones}` y el permiso de avisos de `identidad` (solo presentación y textos).
- OUT: `billetera`, `cuotas` y `autenticador` (V2); lógica, contratos, servicios, `sql` y reglas de dinero (E4 y dueñas); valores de `packages/tokens` (los fija la bóveda y su prueba).
- Ambigüedades registradas:
  - «Un solo set» frente a los dibujos 3D de categoría que Pablo aprobó (D7, 2026-12-06). Supuesto: el dibujo 3D se mantiene en el carrusel y Lucide es el único set de iconos; el respaldo por código es Lucide. Confirmar con la orquestadora.
  - `MiCompra` no trae la categoría: una compra sin foto usa el icono neutro. Darle categoría es un cambio de contrato (E4).

## H1 — Base común
**CA:** Dado un teléfono en claro u oscuro, cuando se ve una categoría, un producto sin foto, un logo caído, una casilla o una tecla, entonces se distingue del fondo y dice qué es.
**DoD:** pruebas del paquete en verde, `verificar_frontend.py diseno`, `dart analyze --fatal-infos`, imágenes de referencia miradas.
**Estado:** HECHO

### H1.S1 — Iconos y respaldos
**CA:** Dado un código de categoría, cuando no hay imagen, entonces se ve su icono; si el código es desconocido, uno neutro.
**DoD:** pruebas de widget nuevas en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Icono por código de categoría | Los 14 códigos de la semilla dan 14 iconos distintos; otro código da el neutro | `flutter test test/unidad/icono_de_categoria_test.dart` → verde | HECHO |
| H1.S1.M2 | El carrusel cae en el icono de su categoría | Sin el dibujo 3D, dos categorías muestran iconos distintos | `flutter test test/widget/carrusel_de_categorias_test.dart` → verde | HECHO |
| H1.S1.M3 | Respaldo de foto (`RespaldoDeFoto`) | Producto sin foto: icono de su categoría sobre fondo distinguible | `flutter test test/widget/respaldo_de_foto_test.dart` → verde | HECHO |
| H1.S1.M4 | Avatar con contorno | Iniciales y logos con contorno, en claro y oscuro (relleno neutro: lo fija una prueba de la casa) | `flutter test test/widget/avatar_sin_foto_valida_test.dart test/widget/roles_de_color_no_estado_test.dart` → verde | HECHO |
| H1.S1.M5 | Iconos de Material del paquete a `IconosDeMarca` | Ningún `Icons.` fuera del catálogo, salvo las estrellas rellenas | `grep -rnE '\bIcons\.' packages/diseno_flutter/lib` → solo excepciones declaradas | HECHO |

### H1.S2 — Contraste y acción principal
**CA:** Dado un control, cuando está vacío, entonces su contorno llega a 3:1 contra su fondo.
**DoD:** prueba de contraste en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Contorno de campos, casillas, radios, interruptor y dígitos del código | ≥ 3:1 en claro y oscuro; la tecla se reconoce por su número y suma relleno y borde | `flutter test test/unidad/contraste_de_controles_test.dart` → verde | HECHO |
| H1.S2.M2 | Acción principal fija abajo | Pieza única reutilizable, 48 dp o más, no tapada por teclado | `flutter test test/widget/cuerpo_con_pie_test.dart test/widget/hoja_de_confirmacion_test.dart` → verde | HECHO |
| H1.S2.M3 | Regresión y goldens del paquete | Suite completa en verde e imágenes miradas | `flutter test` en `packages/diseno_flutter` → verde | HECHO |

## H2 — Pantallas
**CA:** Dada cada pantalla del lote, cuando se abre a 360, 412 y 768, en claro, oscuro y con texto al 200 %, entonces no queda ningún P0 ni P1 abierto.
**DoD:** suite completa de `apps/movil`, imágenes miradas, crítica con puntaje antes y después.
**Estado:** HECHO

### H2.S1 — Tienda, negocio, producto, compras
**CA:** Cada dato y acción lleva icono con sentido y el paso siguiente está dentro de su tarjeta.
**DoD:** `flutter test test/alianzas` en verde y capturas miradas.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Crítica con puntaje, antes | Puntaje por dimensión con evidencia | `evidencia/critica.md`, columna «Antes» | HECHO |
| H2.S1.M2 | Mis compras: una tarjeta por compra | «Calificar» y «Ya la calificaste» dentro de su tarjeta | `flutter test test/alianzas` → verde | HECHO |
| H2.S1.M3 | Tienda y guardados | Producto sin foto con icono de su categoría; tarjetas delimitadas | `flutter test test/alianzas` → verde | HECHO |
| H2.S1.M4 | Negocio | Verificado, categoría y ventas con icono | `flutter test test/alianzas` → verde | HECHO |
| H2.S1.M5 | Producto | Distancia, entrega y vigencia con icono | `flutter test test/alianzas` → verde | HECHO |
| H2.S1.M6 | Calificar | Icono en cada pregunta; publicar siempre a la vista | `flutter test test/alianzas` → verde | HECHO |

### H2.S2 — Chat y permiso de avisos
**CA:** Se distingue qué avisos se eligen y cuáles llegan siempre; el chat usa un solo set.
**DoD:** `flutter test test/conversaciones test/identidad` en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S2.M1 | Permiso de avisos en dos grupos | «Elegís vos» y «Llegan siempre», con icono por tipo | `flutter test test/identidad/permiso_de_avisos_test.dart` → verde | HECHO |
| H2.S2.M2 | Chat | Burbuja recibida distinguible del fondo; iconos de la casa | `flutter test test/conversaciones` → verde | HECHO |

### H2.S3 — Cierre
**CA:** La rama queda verificada y revisable.
**DoD:** todo lo de abajo.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S3.M1 | Suite completa | Sin rojos nuevos frente a la punta de partida | `yarn workspace @aportaya/movil test:suite` → verde | HECHO |
| H2.S3.M2 | Crítica con puntaje, después | Ningún P0 ni P1 abierto | `evidencia/critica.md`, columna «Después» | HECHO |
| H2.S3.M3 | Página privada antes y después | Enlace entregado a la orquestadora | enlace en `REPORTE.md` | HECHO |

## H4 — Segunda vuelta: color, jerarquía y pedidos de E2
Pedida por la orquestadora («visuales antes de TEST») y por E2. Lista cerrada de pantallas: tienda, producto, negocio, guardados, mis compras, tu compra, calificar, lista de mensajes, conversación y permiso de avisos.

**CA:** Dada la tienda, cuando se abre, entonces categorías, negocios y tipos de aviso se distinguen por color además de icono y texto.
**DoD:** suite del paquete y de la app en verde salvo imágenes de referencia, que regenera F1 una sola vez.
**Estado:** HECHO

### H4.S1 — Base, un único commit más
**CA:** E2 puede armar Retirar y Cargar sin tocar el paquete.
**DoD:** `flutter test test/unidad test/widget test/a11y` → verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Tonos suaves (`Tinte`) por categoría y por negocio | Estables, y sin dos categorías vecinas iguales | `flutter test test/unidad/tinte_test.dart test/unidad/icono_de_categoria_test.dart` → verde | HECHO |
| H4.S1.M2 | Vacíos y errores con dibujo grande | El icono preside el estado | captura mirada | HECHO |
| H4.S1.M3 | Pedidos de E2: desglose y cuenta | «Neto» entra a 360 con letra al doble; el número no se parte | `flutter test test/widget/desglose_de_cobro_test.dart` → verde | HECHO |
| H4.S1.M4 | Señal de «hay más abajo» en las hojas | El detalle cortado se desvanece sobre el botón | captura `compra-en-duda` mirada | HECHO |

### H4.S2 — Pantallas
**CA:** Precio y acción pesan más que los datos secundarios.
**DoD:** `flutter test test/alianzas test/conversaciones` → verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S2.M1 | Color y jerarquía en tienda, compras, chat y avisos | Igual que la subtarea | `flutter test test/alianzas test/conversaciones` → verde | HECHO |
| H4.S2.M2 | Averiguar por qué no se ve el dibujo 3D | Causa con evidencia | capturas que cargan el recurso real | HECHO |
| H4.S2.M3 | Devolver las imágenes de referencia a la base | Ninguna difiere de 8c647da7f | `git diff --stat 8c647da7f -- '*.png'` → vacío | DESCARTADO: la orquestadora y F1 decidieron que no entra al repositorio |
| H3.S1.M2 | Sacarla de la rama con un commit propio | Ningún archivo ni mención en configuración | `git ls-files \| grep -ic impeccable` → 0 | HECHO |

## H5 — Correcciones de la orquestadora y segundo lote
**CA:** Dada una persona en Inicio, grupos, perfil o campana, cuando mira una tarjeta o una acción, entonces un icono le dice de qué trata.
**DoD:** suite completa de la app y del paquete en verde; capturas miradas en 360, 412 y 768, claro y oscuro, y a 360 con letra al doble.
**Estado:** HECHO
**OUT:** Cargar y Retirar (E2); `pantalla_de_saldo`, `cuerpo_de_saldo`, `pantalla_mis_grupos`, `pantalla_perfil` y `acceso_al_aporte`, que cambian otras ramas en vuelo.

### H5.S1 — Primera vuelta corregida
**CA:** Marcador, estado, negocio y no leídos se distinguen de un vistazo.
**DoD:** `flutter test test/alianzas test/conversaciones` → verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Marcador guardado en disco sólido | Se distingue del no guardado | captura `tienda` mirada | HECHO |
| H5.S1.M2 | «Entregada y pagada» en un renglón a 360 | No se parte ni achica la letra | captura `mis-compras` mirada | HECHO |
| H5.S1.M3 | Mensajes: color por negocio y fondo en no leídos | Negocios con id distinto pueden diferir; el no leído lleva fondo | captura `lista` mirada | HECHO |

### H5.S2 — Segundo lote
**CA:** Igual que el hito.
**DoD:** `flutter test test/capturas/v1_segundo_lote_capturas_test.dart --update-goldens` y mirarlas.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S2.M1 | Lista y detalle de grupos con iconos y jerarquía | El rol entra en un renglón a 360 | capturas `grupos`, `grupo-abierto`, `grupo-iniciado` miradas | HECHO |
| H5.S2.M2 | Perfil: color por tipo de ajuste | Cuatro ajustes, cuatro colores | captura `perfil` mirada | HECHO |
| H5.S2.M3 | Campana: icono según a dónde lleva el aviso | Una ruta desconocida lleva la campana | `flutter test test/notificaciones` → verde | HECHO |
| H5.S2.M4 | Inicio: grupos con color y acciones con icono; vacíos propios en transparencia, libro y enlace | Ninguno muestra la bandeja genérica | captura `inicio-vacio` mirada | HECHO |
| H5.S2.M5 | `CampoMontoGrande(accion:)`, pedido de E2 | Por omisión no cambia nada | `flutter test test/widget/campo_monto_grande_test.dart` → verde | HECHO |
| H5.S2.M6 | Suite, puertas, lint y tipos | Sin rojos | `yarn turbo run lint typecheck` y suites → verde | HECHO |

### H5.S3 — Revisión de R2
**CA:** Ningún P0 ni P1; los P2 baratos, corregidos.
**DoD:** `flutter test test/alianzas` → verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S3.M1 | Aviso de la compra arriba del detalle | Se ve desde su comienzo a 360, también con letra al doble | `flutter test test/alianzas/retomar_compra_test.dart` → verde | HECHO |
| H5.S3.M3 | Vacíos y errores con alto justo: la acción siempre a la vista | Sin desborde a 320 de ancho y 200, 260 y 340 de alto, letra normal y al doble, dos temas | `flutter test test/widget/estados_con_alto_justo_test.dart` → verde | HECHO |
| H5.S3.M4 | Títulos sin palabras partidas con letra al doble | «Notificaciones», «Guardados» y «Movimientos» enteras | `flutter test test/widget/titulo_entero_test.dart` → verde | HECHO |
| H5.S3.M2 | Compra sin foto en tono de marca | No sale en amarillo junto al estado | captura `mis-compras` mirada | HECHO |

### H5.S4 — Hallazgos de E8 y E2, aprobados por la orquestadora
**CA:** Los accesos de la tienda no se corren, ninguna palabra se parte y ningún renglón queda tapado sin motivo.
**DoD:** suites completas del paquete y la app → verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S4.M1 | Guardados aparece a la izquierda de los otros accesos | Mensajes y Mis compras no cambian de lugar al llegar el catálogo | `flutter test test/alianzas/guardados_test.dart` → verde | HECHO |
| H5.S4.M2 | `CuentaRegresiva` y `EstadoDeTramite` sin palabras partidas | Enteras a 360 con letra al doble en sus otros usos | `flutter test test/widget/titulo_entero_test.dart` → verde | HECHO |
| H5.S4.M3 | El desvanecido de la hoja sale solo si queda texto por ver | Con el detalle a la vista no tapa nada | `flutter test test/widget/desvanecido_inferior_test.dart` → verde | HECHO |

## H3 — Skill impeccable en el repositorio
**CA:** La skill se usó como guía de texto y no queda en el repositorio.
**DoD:** `git ls-files | grep -ic impeccable` → 0.
**Estado:** HECHO

### H3.S1 — Copia de texto
**CA:** Solo `SKILL.md`, `reference/`, licencia, NOTICE y procedencia.
**DoD:** igual que el hito.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Copiar y declarar procedencia | Ningún ejecutable; commit anotado | `find .claude/skills/impeccable -type f ! -name '*.md' ! -name LICENSE` → vacío | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| E4 mueve la tienda mientras tanto | Conflictos | Unir su punta seguido; avisar qué archivos toco |
| El contorno nuevo cambia muchas imágenes de referencia | Revisión larga | Mirarlas en planchas, agrupadas por pantalla |
| Goldens de macOS y Linux difieren | Rojos falsos | Correr antes la línea base sin cambios |
