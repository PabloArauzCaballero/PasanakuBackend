# Plan — V1: base visual común y pantallas de tienda, compras, chat y permiso de avisos

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-25-visual-impeccable` (encargo), rama `claude/e4-app-marketplace-20261225-h12` (5112544c0)
- Resultado observable: quien usa la app en el celular distingue cada tarjeta, categoría, producto y control de un vistazo, y encuentra el paso siguiente dentro de lo que está mirando.
- Kill-test: abrir la tienda a 360 dp con los dibujos y las fotos caídos; si dos categorías distintas muestran el mismo icono, o un producto sin foto no se distingue del fondo, no está hecho.

## Alcance
- IN: `packages/diseno_flutter`; `apps/movil/lib/pantallas/{alianzas,conversaciones,notificaciones}` y el permiso de avisos de `identidad` (solo presentación y textos); `.claude/skills/impeccable`.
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

## H3 — Skill impeccable en el repositorio
**CA:** Dada una sesión nueva, cuando busca la skill, entonces encuentra solo texto, con licencia y procedencia.
**DoD:** `find .claude/skills/impeccable -type f` sin scripts ni hooks.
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
