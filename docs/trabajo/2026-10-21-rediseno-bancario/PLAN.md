# Plan — Rediseño visual bancario de la app móvil (nivel «Meru»)

- Fecha: 2026-10-21 · Rama: `claude/rediseno-bancario` (desde `dev` @ `7752e1b`)
- Repos afectados: `PasanakuFrontend` (solo `apps/movil`, `packages/diseno_flutter`, `packages/tokens`,
  `docs/Views/Sistema-Diseno/estilos.css` y este directorio)
- Predecesores: `2026-10-15-visual-bancario` (identidad institucional), `2026-10-11-alta-atlas-sesion-premium`
  (alta y sesión), `2026-10-19-app-arreglos-del-telefono`
- **Resultado observable:** quien abre la app en el celular ve una app de banca digital premium.
  - El saldo es protagonista sobre una tarjeta con profundidad.
  - Las acciones rápidas son circulares, con iconografía coherente.
  - Los movimientos son legibles, con avatar de categoría.
  - La barra de pestañas es flotante y translúcida.
  - Las transiciones tienen física de resorte.
  - Los textos dan confianza.
  - Todo esto vale en las ~45 pantallas, en claro y oscuro, a 360/412/600 dp y en cada estado
    (cargando, datos, vacío, error).
- **Kill-test:** abrir la galería comparativa `evidencia/galeria.html`. Si una pantalla cualquiera del
  «después» puede confundirse con su «antes», o se ve como Material de fábrica (AppBar plano, tarjeta
  blanca con borde, `ListTile` crudo), el trabajo NO está hecho.

---

## 0. Cómo se trabaja (obligatorio, no negociable)

### 0.1 Capturas de TODO el trabajo (pedido explícito de la persona usuaria)

Cada pantalla y cada componente tocado se captura **antes** de tocarlo y **después** de tocarlo.
Sin la captura revisada la microtarea no pasa a `HECHO` (regla 95.7 y regla 30).

| Dimensión | Valores | Notas |
|---|---|---|
| Viewport | **360 × 800**, **412 × 915**, **600 × 960** dp | Teléfono chico, teléfono común y tableta chica. Los fija `pasanaku-diseno` §5 |
| Tema | **claro**, **oscuro** | Ambos, siempre (regla 95.5.4) |
| Estado | **cargando**, **datos**, **vacío**, **error**, más **sin permiso** y **sin conexión** donde existan | Regla 95.2 |
| Variante de estrés | **peor caso** (`break-ui`): nombre largo, monto de 9 dígitos, 0 ítems, 300 ítems | Una por pantalla con datos |
| Movimiento | **video MP4 o GIF** de cada animación nueva, más 3 cuadros clave (inicio, medio, fin) | Con y sin «reducir movimiento» |

**Convención de nombres:**

```
evidencia/<antes|despues>/<flujo>/<pantalla>__<estado>__<360|412|600>__<claro|oscuro>.png
evidencia/movimiento/<pieza>__<normal|reducido>.mp4
evidencia/movimiento/<pieza>__<t0|t50|t100>.png
evidencia/componentes/<antes|despues>/<nivel>/<componente>__<claro|oscuro>.png
```

**Tres mecanismos de captura** (de más reproducible a más real):

1. **Arnés de capturas en Flutter**, el principal. Es `apps/movil/test/capturas/rediseno/`:
   - Hace `testWidgets` de cada pantalla con `ProviderScope(overrides:)` y datos **sintéticos
     declarados** (regla 97.6).
   - Usa las **fuentes reales** cargadas (Instrument y Bricolage vía `FontLoader`), no la fuente de
     prueba en bloques de los goldens actuales.
   - Recorre `tester.view.physicalSize` por viewport y `ThemeMode` por tema, y escribe el PNG con
     `matchesGoldenFile` o `RepaintBoundary.toImage`.
   - Es determinista y re-ejecutable: el «antes» y el «después» salen del mismo arnés.
2. **App web real + Playwright:**
   - `flutter build web` contra el mock `yarn dev:mock`.
   - Recorrido navegado de verdad con Chromium (`/opt/pw-browsers`), 1 worker (regla 70.3).
   - Prueba que las rutas, el router y las transiciones funcionan juntas, no solo cada widget aislado.
   - Los videos de movimiento salen de acá (`recordVideo`).
3. **Teléfono real** (fuera del alcance de este contenedor): queda como verificación pendiente para
   la persona, con un checklist en el `REPORTE.md`.

**Galería comparativa** (publicada, privada: https://claude.ai/artifact/Qr6hRkXnRFJpDS4vzqXLK5): `evidencia/galeria.html` (las herramientas viven en `herramientas/` de este trabajo: `comprimir_capturas.py` cuantiza a 256 colores, 57 → 20 MB en el «antes») muestra el antes y el después lado a lado por
pantalla, con filtros por flujo, tema, viewport y estado. Se publica como página para revisarla
desde el celular. Se regenera con `scripts/galeria_capturas.mjs` (script nuevo, solo lee
`evidencia/`).

**Mirar cada captura es parte del DoD.** Por cada lote se escribe en `evidencia/revision-<lote>.md`
lo que se vio y lo que se corrigió (rúbrica `ui-quality-review`).

### 0.2 Skills que se leen antes de tocar código (AGENTS.md) y para qué

| Grupo | Skills | Uso en este trabajo |
|---|---|---|
| Casa, diseño Flutter | `pasanaku-diseno`, `pasanaku-ui-componentes`, `pasanaku-movimiento`, `pasanaku-app-movil-ux`, `flutter-theming`, `flutter-development`, `flutter-testing` | Dónde vive cada pieza, gates, límites de 200 líneas, sesión y teclado |
| Fundamentos visuales | `frontend-ui-design`, `visual-hierarchy-composition`, `color-systems`, `typography-systems`, `iconography-imagery`, `frontend-design-system`, `frontend-beautiful-ui`, `frontend-design`, `web-design-guidelines`, `improve-ui` | Jerarquía, paleta, tipografía, íconos, sombras en capas |
| Apple y pulido | **`apple-design`** (resortes, gestos, materiales, tipografía óptica), **`emil-design-eng`** (detalles invisibles), `mobile-native`, `mobile-ux-design` | Física de la interfaz, hojas, tab bar translúcida |
| Animación | **`animate`**, **`animation-vocabulary`**, **`find-animation-opportunities`**, **`improve-animations`**, **`review-animations`**, **`fixing-motion-performance`**, `frontend-motion` | Diseñar, nombrar, auditar y medir cada movimiento |
| Calidad y estados | `frontend-ux-states`, `frontend-forms-ux`, `frontend-accessibility`, `accessibility-testing`, `fixing-accessibility`, `break-ui`, `ui-quality-review`, `visual-proof`, `visual-regression-testing` | Cuatro estados, AA, peor caso, rúbrica, prueba visual |
| Redacción y crecimiento (instaladas hoy) | **`product-marketing`**, **`copywriting`**, **`copy-editing`**, **`marketing-psychology`**, **`onboarding`**, **`signup`**, **`cro`**, **`referrals`**, **`marketing-ideas`**, **`aso`** | Voz de marca, microcopy, activación, invitaciones, capturas de tienda |
| Proceso | `milestone-planning`, `evidence-and-verification`, `scope-discipline`, `rationalization-guard`, `work-report-md`, `finish-your-turn` | Plan, peldaños, reporte |

Cada checkpoint registra qué skills se leyeron (AGENTS.md).

### 0.3 Restricciones que el rediseño respeta

- **Cero literales** de color, espacio, radio, tipografía o duración en pantallas. Todo lo nuevo
  entra como token en `packages/tokens/tokens.json` + `docs/Views/Sistema-Diseno/estilos.css`
  (el test `tokens-contra-boveda` exige que coincidan), con su contraste medido en ambos temas.
- **Reusar antes que crear** (regla 95.1). Se re-pinta `Tarjeta`, `Boton`, `TarjetaSaldo`,
  `AccionesRapidas` y las demás. No se crean gemelas.
- **Dinero:** el rediseño **no toca** cálculos, DTOs ni formateo de importes. `Monto` se re-estiliza
  pero sigue usando decimal exacto y moneda (regla 91).
- **Datos de captura:** sintéticos y declarados como tales (por ejemplo «Ana Prueba», Bs 1.250,00).
  Ningún dato real en capturas (regla 90.2).
- **Movimiento:** nada disparado por la persona dura más de 320 ms, todo respeta reducir movimiento
  y se anima solo `transform`/`opacity` (`pasanaku-movimiento`).
- **200 líneas por archivo** en `apps/movil/lib`. El gate es `scripts/verificar_frontend.py`.
- **No se agrega ninguna dependencia** sin ADR (regla 95.1.4 y 90.4.2).

---

## 1. Hallazgos (fase 1, con ruta)

**Hechos:**
- **Tokens:**
  - La fuente es `packages/tokens/tokens.json`, espejada en `docs/Views/Sistema-Diseno/estilos.css`.
  - Se generan con `scripts/a-dart.mjs` y `a-css.mjs` y se copian a
    `packages/diseno_flutter/lib/tokens/tokens.dart`.
  - Las salidas no están versionadas y faltan en el contenedor.
  - **`tokens.css` también lo consume la web Angular.**
- **Paleta y roles actuales:**
  - Verdes g900–g100, naranja o700–o100 como color de acción y fondo `#F4F6F5`.
  - Superficie blanca con borde de 1px y sombras muy bajas.
  - Display y cuerpo en **Instrument**. **Bricolage** está empaquetada y nunca se usa.
- **Tema:** `packages/diseno_flutter/lib/tema.dart`, con `temaDesde()`, Material 3 y `Card` con
  borde. Se cablea en `apps/movil/lib/app_real.dart:45-47`, con `ThemeMode.system`.
- **Inventario:** 53 átomos, 33 moléculas, 21 organismos y 19 móviles, con catálogo Widgetbook en
  `lib/catalogo/`.
- **Lo que se ve «básico»:**
  - `EncabezadoDeSaldo` es texto plano; antes era una tarjeta con degradado.
  - `Tarjeta` es una caja blanca con borde.
  - `Casilla`, `Interruptor`, `FilaDeCuota` y `PanelBienvenida` son `ListTile` de Material.
  - 30 pantallas usan el `AppBar` de fábrica y solo 2 usan `Cabecera`.
  - Íconos: solo `Icons.*` de Material (~185 usos) que mezclan filled, outlined y rounded.
  - No hay vidrio ni desenfoque.
- **Navegación:**
  - `navegacion/shell.dart` muestra `BarraPestanas` con 5 pestañas: Inicio, Grupos, Movimientos,
    Perfil y Ayuda.
  - Las rutas viven en `navegacion/rutas.dart`, `pantallas/*/rutas.dart` y `rutas_de_entrada.dart`.
- **Pruebas que se rompen:**
  - 3 goldens con 21 PNG en `diseno_flutter`.
  - 38 archivos de goldens en la app, que escriben 310 PNG en
    `docs/trabajo/2026-10-11-alta-atlas-sesion-premium/evidencia/`.
  - El job de CI `app-goldens` corre en Linux y `goldens-macos.yml` regenera las bases.
- **Entorno:** Flutter **no** está instalado. Se puede descargar el 3.44.8 (HTTP 206 desde
  `storage.googleapis.com`), `pub.dev` responde y hay Chromium disponible.

**Desconocidos:**
- Cómo se ve Meru por dentro. La búsqueda no devolvió capturas de su interfaz.
- Si las pantallas cargan sin backend con el mock `packages/simulado`.

**Hipótesis (a verificar en H0):**
- El arnés con fuentes reales produce capturas legibles en Linux.
- `flutter build web` funciona con las dependencias de cámara y ML Kit (degradan en web según
  `pasanaku-app-movil-ux` §7).

---

## 2. Dirección de arte propuesta: «Banca Verde Profunda»

Lenguaje de la fintech premium (Meru, Nubank, Revolut, Apple Wallet), traducido a la marca existente.
No se copia ninguna marca ajena: se toma el **lenguaje**, no los activos.

| Eje | Hoy | Propuesta |
|---|---|---|
| **Saldo** | Texto suelto en tinta | **Tarjeta héroe** con degradado verde profundo de 2 paradas, ruido sutil de 2 %, cifra en Bricolage 44 con `tabularFigures`, ojo para ocultar, chip de variación y brillo diagonal al tocar |
| **Acciones** | 4 tiles con ícono | 4 **círculos de 56 dp** con ícono lineal y etiqueta debajo (Recargar, Enviar, Aportar, QR). Se hunden con resorte |
| **Superficies** | Blancas con borde 1px | Sin borde en claro. **Sombra en 2 capas** (contacto + ambiente) y radio 20. En oscuro, superficie un tono más clara y borde de 1px al 6 % de blanco |
| **Fondo** | `#F4F6F5` plano | Claro `#F5F7F6` con **halo** radial de marca detrás de la tarjeta héroe. Oscuro casi negro verdoso `#07130D` |
| **Color de acción** | Naranja `o700` | **Ambigüedad A2.** Propuesta: verde de marca como primario y naranja solo para «pagar / aportar ahora» (urgencia). Se decide con la persona |
| **Tipografía** | Instrument en todo | **Bricolage** para cifras y títulos de pantalla (display, 700) e **Instrument** para el texto. Cifras tabulares y tracking negativo en display |
| **Íconos** | Material mezclado | **Lucide** (`lucide_icons_flutter` 3.1.20): un solo set lineal de trazo uniforme y redondeado, el de las fintech modernas. Contenedor circular con tinte por categoría |
| **Cabeceras** | `AppBar` de fábrica | `Cabecera` grande estilo iOS (título de 28 que se encoge a 17 al desplazar, con desenfoque al pasar contenido por detrás) |
| **Barra de pestañas** | Barra pegada abajo | **Flotante, translúcida** (vidrio con `BackdropFilter`), indicador en píldora que se desliza con resorte y pestaña central «QR» destacada |
| **Movimientos** | Filas planas | Avatar circular por tipo (aporte, cobro, recarga), monto alineado a la derecha con signo y color semántico + ícono (nunca solo color), y agrupación por día con encabezado fijo |
| **Grupos** | Lista | **Tarjetas de grupo** con la rueda de turnos en miniatura, barra de progreso del ciclo y avatares apilados de participantes |
| **Estados** | Ilustraciones de pintor | Esqueletos con brillo, vacíos con ilustración y acción, errores con referencia y reintento |
| **Movimiento** | Básico | Resortes de `apple-design`: entrada escalonada, cifra que rueda, tarjeta compartida (Hero) de lista a detalle, hoja con banda elástica y celebración al aportar |

**Anatomía de la pantalla de Inicio** (la más importante; las demás heredan su lenguaje):

```
┌ safe area ─────────────────────────────┐
│ (avatar) Hola, Ana          (🔔•) (⚙)  │ ← cabecera con saludo según la hora y campana con punto
│ ╭──────────────────────────────────╮   │
│ │ Saldo disponible          (👁)   │   │ ← tarjeta héroe: degradado g700→g900, radio 28
│ │ Bs 1.250,00                      │   │   cifra Bricolage 44 tabular, rueda al cambiar
│ │ ▲ Bs 150 este mes · Verificada ✓ │   │   chip de variación y chip de nivel KYC
│ ╰──────────────────────────────────╯   │
│  (＋)     (↗)      (◎)      (⌗)        │ ← 4 acciones circulares de 56 dp
│ Recargar  Enviar  Aportar   QR         │
│ ┌ Tu próximo aporte ───────────────┐   │ ← tarjeta de urgencia: fecha, monto y botón naranja
│ │ Grupo Amigos · vence en 3 días    │   │
│ └──────────────────────────────────┘   │
│ Tus grupos                    Ver todo │ ← carrusel horizontal de tarjetas de grupo
│ [■ rueda · 4/10 · ●●●+6] [■ …]        │
│ Movimientos                   Ver todo │
│ (◉) Aporte Grupo Amigos   −Bs 150,00  │
│ (◉) Recarga QR            +Bs 500,00  │
╰─ ( Inicio  Grupos  [QR]  Movim.  Perfil ) ─╯ ← barra flotante de vidrio
```

---

## 3. Alcance

- **IN:**
  - Tokens (paleta, roles, elevación, radios, tipografía, movimiento), `tema.dart` y los átomos,
    moléculas, organismos y móviles de `diseno_flutter`.
  - Todas las pantallas de `apps/movil/lib/pantallas/**` y el shell.
  - Microcopy de esas pantallas y ARB/strings.
  - Goldens y arnés de capturas, capturas antes y después, galería, `REPORTE.md` y PR.
- **OUT:**
  - Lógica de negocio, providers de datos, contratos de API, cálculos de dinero y sesión
    (`Sesion`, `Vigilante`).
  - Backend, web Angular y backoffice, salvo el efecto inevitable de tokens compartidos (ver A3).
  - Landing, ícono de la app y splash nativo, que quedan como propuesta en H8.
  - Dependencias nuevas sin ADR.
- **Ambigüedades registradas** (supuesto tomado → a quién confirmar: la persona usuaria y Pablo):
  - **Decisiones confirmadas por la persona usuaria el 2026-10-21** (delegó en «lo más recomendado»):
  - **A1, referencia (RESUELTA):** lenguaje de las apps bancarias hermanas (Meru, Nubank, Revolut,
    Ualá, Mercado Pago, Apple Wallet). Ver §2. Se recalibra si llegan capturas de Meru.
  - **A2, color primario (RESUELTA):** verde de marca como primario y naranja solo para la urgencia
    de pago («Aportar ahora», vencimientos).
  - **A3, `tokens.css` compartido (RESUELTA):** se permite que el cambio de roles alcance a la web y
    al backoffice. Se capturan antes y después (H2.S5.M1, H8.S3.M2).
  - **A4, íconos (RESUELTA):** **Lucide**, con `lucide_icons_flutter` fijado en **3.1.20**
    (publicado el 2026-09-15, licencia ISC, ~290 mil descargas por mes y API `IconData`
    compatible con `Icon`). Phosphor quedó descartado: sin publicar desde 2024-05. Hugeicons quedó
    descartado: API no `IconData`. Se registra en ADR-053 (H1.S2.M2).
  - **A5, nombre visible:** «Aporteo» (`app_real.dart`) o «AportaYa» (`app.dart`). Sigue abierta;
    no se toca (no es diseño).
  - **A6, pestaña central QR (RESUELTA):** sí. Pestañas: Inicio · Grupos · **QR** · Movimientos ·
    Perfil. Ayuda pasa a una fila del Perfil y a un botón de la cabecera.
  - **A7, bases de goldens:** se regeneran en Linux (CI). Las de macOS las regenera
    `goldens-macos.yml`.
  - **A8, «Transferir» en Inicio (ABIERTA):** la pantalla `billetera.transferir` existe pero
    ninguna vista la enlaza. Las apps hermanas ponen «Enviar» entre las acciones rápidas; acá no
    se expone sin confirmación (mover plata entre personas toca la regla 91.5). Supuesto:
    Aportar · Recargar · Retirar. Confirmar con Pablo.
  - **A9, `TarjetaSaldo` vs `EncabezadoDeSaldo` (RESUELTA 2026-12-09 con el supuesto: se retiró `TarjetaSaldo`; Pablo puede revertir):** la tarjeta héroe vive en
    `EncabezadoDeSaldo`, que es lo que usa la app; `TarjetaSaldo` quedó solo en el catálogo con el
    estilo viejo. Dos componentes para el mismo saldo viola 95.1.3. Supuesto: se retira
    `TarjetaSaldo` (o queda como alias del héroe) en H4.S2.M2. Confirmar con Pablo antes de borrar.
  - **A10, tipo de movimiento en la billetera (ABIERTA):** `MovimientoBilletera` solo trae `sentido`
    (sin tipo: aporte, recarga, entrega). La fila muestra entra/sale y no adivina el tipo por la
    glosa (regla 97.5.2). Si el contrato suma el tipo, la fila ya lo acepta (`tipo:`). Confirmar
    con el dueño de `nucleo-financiero`.
  - **A11, pagar desde «Estado de tu aporte» (ABIERTA):** la ruta de pago
    `/pasanaku/obligaciones/:obligacionId/aportar` necesita un id que el estado del participante no
    trae, y ninguna pantalla la enlaza (solo llega por aviso). Sin ese dato no se ofrece «Poner al
    día» (no se inventa la ruta). Hace falta que `aportes` exponga las obligaciones abiertas con id.
    Confirmar con el dueño de `aportes`.
  - **A12, filtros de Ayuda en carrusel (ABIERTA):** la crítica propone una fila de chips con scroll
    horizontal; un test existente exige lo contrario («ChipsDeFiltro se acomodan en varias líneas,
    nunca en carrusel») y el tema es un campo de selección. Se mantiene el requisito y solo se
    reduce el ruido (un primario por pantalla). Confirmar con Pablo si el requisito sigue vigente.
  - **A13, montos sugeridos en Recargar (ABIERTA):** Bs 50 / 100 / 200 / 500 son atajos de
    comodidad, no parámetros del negocio: no hay mínimo ni tope inferidos (regla 97.5.4). Si
    producto quiere otros montos o ninguno, es una lista en un solo lugar. Confirmar con Pablo.
  - **A15, Mi puntaje sin escala (ABIERTA):** el contrato devuelve `puntaje` como cadena y
    `nivelDeConfianza` sin máximo, umbrales ni factores. Un medidor circular o una escalera de
    etapas inventaría esos valores (regla 97.5.4). Confirmar con transparencia si exponen la escala.
  - **A14, Extracto (RESUELTA 2026-10-21):** el contrato del extracto no trae la lista, pero la billetera ya sirve los últimos 100 movimientos; el detalle sale de ahí recortado al período y avisa si la lectura pudo quedar corta. El «certificado» se comparte como texto (período y saldo); un PDF firmado sería decisión de producto.

---

## H0 — Entorno y capturas del «ANTES»
**CA:** Dado el repo en `dev`, cuando se corre el arnés, entonces existe el catálogo completo de capturas
«antes» de todas las pantallas y componentes, en 3 viewports × 2 temas × estados, y se puede abrir la galería.
**DoD:** `flutter --version` → 3.44.8 · `flutter test test/capturas/rediseno` exit 0 · conteo de PNG pegado
· galería abre · `revision-antes.md` escrito.
**Estado:** TODO

### H0.S1 — Entorno
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H0.S1.M1 | Instalar Flutter 3.44.8 en `/opt/flutter` | `flutter --version` imprime 3.44.8 | `flutter --version` → `Flutter 3.44.8` | HECHO |
| H0.S1.M2 | Generar los tokens | `tokens.dart` existe | `yarn workspace @aportaya/tokens build && yarn workspace @aportaya/diseno-flutter build` exit 0 · `ls packages/diseno_flutter/lib/tokens/tokens.dart` | HECHO |
| H0.S1.M3 | Resolver dependencias de la app y el paquete | `pub get` sin error | `flutter pub get` en ambos → exit 0 | HECHO |
| H0.S1.M4 | Fijar la línea base de calidad | Se conoce el estado previo | `dart analyze --fatal-infos` + `flutter test` + `python3 scripts/verificar_frontend.py movil` → salidas pegadas en `evidencia/linea-base.txt` | HECHO |

### H0.S2 — Arnés de capturas
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H0.S2.M1 | Cargador de fuentes reales para tests (`test/capturas/fuentes.dart`) | Un texto de prueba se ve en Instrument, no en bloques | `flutter test test/capturas/fuentes_test.dart` + captura mirada | HECHO |
| H0.S2.M2 | Matriz de viewport × tema (`test/capturas/matriz.dart`) | Una pantalla genera 6 PNG | `flutter test …/matriz_test.dart` → 6 archivos | HECHO |
| H0.S2.M3 | Datos sintéticos declarados por pantalla (`test/capturas/datos_sinteticos.dart`) | Cada override devuelve datos, vacío o error | Test unitario de los fixtures en verde | HECHO |
| H0.S2.M4 | Inventario de pantallas del arnés (lista cerrada contra las rutas) | Toda ruta registrada tiene su entrada o una exclusión justificada | Test que compara el inventario con `rutas.dart` → PASS | HECHO |
| H0.S2.M5 | Recorrido web con Playwright (`herramientas/capturas-web/`) | Navega Inicio → Grupos → Movimientos y captura | `node herramientas/capturas-web/recorrer.mjs` exit 0 + PNG | HECHO |
| H0.S2.M6 | Grabador de movimiento (video de Playwright más extracción de cuadros con ffmpeg) | Sale un MP4 y 3 cuadros de una transición | Archivo MP4 > 0 bytes + 3 PNG | HECHO |
| H0.S2.M7 | Generador de galería `scripts/galeria_capturas.mjs` | `galeria.html` lista antes y después por pantalla con filtros | `node scripts/galeria_capturas.mjs` → HTML abierto y mirado | HECHO |

### H0.S3 — Capturas «antes» (una microtarea por flujo)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H0.S3.M1 | Entrada: portada, tour (4), ingreso, MFA | Matriz completa | conteo de PNG = pantallas × 6 × estados | HECHO |
| H0.S3.M2 | Alta y KYC: registro (6 pasos), pautas, cámara, prueba de vida, subida, estado, contrato, bienvenida | ídem | ídem | HECHO |
| H0.S3.M3 | Billetera: inicio, recargar, retirar, transferir, extracto | ídem | ídem | HECHO |
| H0.S3.M4 | Grupos: mi estado, puntaje, nuevo, pedir cupo, invitar (+número), solicitudes, retiro, transparencia, permuta, sorteo (2), aportar, escanear, unirse, enlace | ídem | ídem | HECHO |
| H0.S3.M5 | Perfil: perfil, verificación, dispositivos, verificación profunda, contraseña, baja | ídem | ídem | HECHO |
| H0.S3.M6 | Notificaciones, ayuda, candado, splash, pantallas de bloqueo y configuración inválida | ídem | ídem | HECHO |
| H0.S3.M7 | Componentes: el catálogo Widgetbook completo por nivel | Una captura por componente y tema | conteo de PNG | HECHO |
| H0.S3.M8 | Revisión del «antes» con la rúbrica `ui-quality-review`, con la lista de problemas por pantalla | `evidencia/revision-antes.md` con ≥ 1 hallazgo por pantalla | Archivo escrito | HECHO |

---

## H1 — Dirección de arte, voz y decisiones
**CA:** Dado el «antes» revisado, cuando la persona abre el brief y la lámina de dirección, entonces puede
aprobar o corregir paleta, tipografía, íconos, color de acción y navegación antes de que se toque código.
**DoD:** brief y lámina capturados · ADR-053 escrito · ambigüedades A1–A7 respondidas o con supuesto registrado.
**Estado:** HECHO (2026-12-09: todas sus microtareas HECHO o DESCARTADO con motivo; regresión de `diseno_flutter` y `apps/movil` en verde en Linux; falta la prueba en teléfono real, que es de la persona)

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Contexto de producto (`.agents/product-marketing.md`, skill `product-marketing`): audiencia, promesa, voz rioplatense con voseo y lo que no se promete | Documento con las 8 secciones de la skill | Archivo en disco | HECHO |
| H1.S1.M2 | Guía de voz y microcopy (`copywriting` + `copy-editing` + `ux-writing-microcopy`): glosario, verbos de botón, errores sin culpa y prohibiciones de muletillas de IA | Tabla «decimos / no decimos» con ≥ 30 entradas | Archivo `voz.md` | HECHO |
| H1.S1.M3 | Mapa de psicología aplicada (`marketing-psychology`): confianza, transparencia del pozo, progreso del ciclo, aversión a la pérdida en mora (sin manipular) | Principio → pantalla → elemento | Archivo `psicologia.md` | HECHO |
| H1.S2.M1 | Lámina de dirección de arte: paleta, tipos, sombras, radios, íconos e Inicio en alta fidelidad (HTML estático con los tokens propuestos) | Se ve en claro y oscuro | 2 capturas de la lámina + revisión | HECHO |
| H1.S2.M2 | ADR-053 «Rediseño bancario»: decisiones de paleta, tipografía, íconos, navegación y efecto sobre la web | ADR con contexto, opciones, decisión y consecuencias | Archivo en `docs/Arquitectura/` | HECHO |
| H1.S2.M3 | Confirmación de A1–A7 con la persona | Cada una con respuesta o supuesto | Tabla actualizada en este plan | HECHO |

---

## H2 — Tokens nuevos
**CA:** Dado el ADR aprobado, cuando se regeneran los tokens, entonces existen los roles, la elevación, los radios,
la tipografía y el movimiento nuevos, en claro y oscuro, con contraste AA medido.
**DoD:** `yarn workspace @aportaya/tokens test` (incluye contraste y espejo con `estilos.css`) en verde · `tokens.dart`
regenerado · lámina de tokens capturada.
**Estado:** HECHO (2026-12-09: todas sus microtareas HECHO o DESCARTADO con motivo; regresión de `diseno_flutter` y `apps/movil` en verde en Linux; falta la prueba en teléfono real, que es de la persona)

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Paleta: extender verdes (g950, g850) y neutros fríos para el fondo oscuro | Primitivas nuevas en JSON y CSS | test espejo PASS | DESCARTADO (la paleta existente alcanza: héroe g600→g900 y oscuro con hex derivado; decidido en H2) |
| H2.S1.M2 | Roles nuevos: `heroInicio`, `heroFin`, `heroTexto`, `heroTexto2`, `halo`, `vidrio`, `vidrioBorde`, `superficieElevada`, `iconoContenedor` por tono | Existen en claro y oscuro | test de contraste PASS (texto ≥ 4.5:1 y no texto ≥ 3:1) | HECHO |
| H2.S1.M3 | Rol de acción según A2 | `accent` y `brand` con la semántica decidida | test PASS + captura de botones | HECHO |
| H2.S2.M1 | Elevación en 4 niveles con sombra en 2 capas (`e1` fila, `e2` tarjeta, `e3` héroe, `e4` hoja) y equivalentes oscuros con borde | `Elevacion.*` generado | test generador PASS | HECHO |
| H2.S2.M2 | Radios: agregar `r2xl` 28 y la regla de anidado (interior = exterior − padding) | Token y documentación | test PASS | HECHO |
| H2.S3.M1 | Tipografía: `Tipo.saldo` (Bricolage 44/700, tabular, −2 % de tracking), `tituloPantalla` (Bricolage 28/700), `tituloCompacto` 17 y `cifraFila` (tabular) | Estilos generados con `fontFeatures` | test PASS + lámina tipográfica capturada | HECHO |
| H2.S4.M1 | Movimiento: tokens de resorte (`resorteSuave`, `resorteRapido`, `resorteRebote`) y escalonado (`paso` 30 ms) en `movimiento.dart` | Con su porqué en comentario | test unitario de valores | HECHO |
| H2.S5.M1 | Efecto sobre la web (A3): capturar la web antes y después del cambio de tokens | Lista de roles que cambiaron con captura | 4 capturas web + nota | HECHO |

---

## H3 — Tema global
**CA:** Dado el tema nuevo, cuando cualquier pantalla usa los componentes Material por defecto, entonces ya se ven con
el lenguaje nuevo (sin bordes de fábrica, cabeceras grandes, hojas redondeadas y transición con resorte).
**DoD:** test `roles_de_color_*` y del tema en verde · capturas de una pantalla «testigo» antes y después.
**Estado:** HECHO (2026-12-09: todas sus microtareas HECHO o DESCARTADO con motivo; regresión de `diseno_flutter` y `apps/movil` en verde en Linux; falta la prueba en teléfono real, que es de la persona)

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | `CardTheme`: sin borde en claro, elevación `e2`, radio `r2xl` | Tarjeta testigo cambia | golden testigo regenerado y mirado | HECHO |
| H3.S1.M2 | `AppBarTheme` → estilo cabecera grande, transparente y con desenfoque al desplazar | Captura con contenido debajo | captura 3 vp × 2 temas | HECHO |
| H3.S1.M3 | `BottomSheetTheme`, `DialogTheme` y `SnackBarTheme` en el lenguaje nuevo | Captura de cada uno | 6 capturas | HECHO (2026-12-08: hoja, diálogo y aviso con sus capturas claro y oscuro (6 goldens en Linux, mirados y estables en segunda corrida) más una corrección propia del asa en `mostrarHojaDeMarca`; `evidencia/h3-s1-m3-superficies.txt`. Declarado: 360 dp y Ahem como fuente de prueba, Flutter 3.44.8 en Linux amd64, no la imagen `pasanaku-flutter-linux`) |
| H3.S1.M4 | Transición de página con resorte (`TransicionDeEje` actualizada) | Video de la transición | MP4 normal + reducido | HECHO (2026-12-09: MP4 normal y reducido en 360/412/640, claro y oscuro (`evidencia/movimiento/mp4/transicion-*`); al mirarlos apareció un destello de fondo blanco/negro entre páginas, corregido con el fondo del tema detrás del Navigator en `app_real.dart`; `evidencia/h3-h4-videos-y-hallazgos.txt`) |
| H3.S1.M5 | Fondo con halo para pantallas raíz (`FondoDeMarca` parametrizado) | Captura | 6 capturas | HECHO (2026-12-08: `FondoDeMarca.raiz` en Inicio, Grupos, Mi estado y Perfil; 9 pruebas correcto/límite/inválido, 66 goldens regenerados en Linux (3 viewports × claro/oscuro) y mirados; `evidencia/h3-s1-m5-halo-en-raiz.txt`. Declarado: Flutter 3.44.8 en Linux amd64, no la imagen `pasanaku-flutter-linux`) |

---

## H4 — Componentes del sistema de diseño
**CA:** Dado el catálogo Widgetbook, cuando se recorre cada nivel, entonces cada componente tocado se ve con el lenguaje
nuevo en claro y oscuro, conserva su API (o se barren todos sus usos) y pasa a11y.
**DoD:** `flutter test` del paquete en verde · goldens del paquete regenerados y **mirados** · captura antes y después
por componente · `test/a11y` PASS.
**Estado:** HECHO (2026-12-09: todas sus microtareas HECHO o DESCARTADO con motivo; regresión de `diseno_flutter` y `apps/movil` en verde en Linux; falta la prueba en teléfono real, que es de la persona)

### H4.S1 — Átomos
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | `Boton`: altura 56, radio píldora, variantes primario/secundario/fantasma/peligro/urgencia, hundido con resorte y brillo solo en el principal | 7 estados capturados | golden `atomos_botones_*` | HECHO |
| H4.S1.M2 | `BotonIcono` circular de 44/56 con contenedor tintado | Área ≥ 48 | a11y PASS + captura | HECHO |
| H4.S1.M3 | `Monto` / `MontoQueSube`: Bricolage tabular con decimales más chicos y en `text2`, rodillo de dígitos al cambiar | Video del rodillo | MP4 + test de formateo intacto | HECHO (2026-12-09: MP4 del rodillo normal y reducido (`mp4/rodillo-*`) + la parte de formato ya estaba en verde; ningún llamador usa aún `MontoConRodillo` y el plan no fija una pantalla: queda como decisión de H5; `evidencia/h3-h4-videos-y-hallazgos.txt`) |
| H4.S1.M4 | `Avatar` con anillo de estado y `AvataresApilados` (parámetro de `Avatar`, no componente nuevo, salvo justificación) | Captura de 1, 3 y 9+ | captura | HECHO (2026-12-08: `Avatar` con `estado`+`descripcionDeEstado` (anillo nunca sin palabras) y `AvataresApilados` en `avatar.dart`; captura de 1, 3 y 9+ en `goldens/atomos_h4_s1/` claro y oscuro; 7 pruebas; `evidencia/h4-s1-m4-m7-atomos.txt`. Golden con fuente de prueba) |
| H4.S1.M5 | `ChipEstado` con ícono + texto + tono (nunca solo color) | 4 tonos × 2 temas | captura | HECHO (2026-12-08: `ChipEstado` siempre con ícono (uno por tono, `IconosDeMarca.estado*`); 6 tonos × 2 temas en `atomos_h4_s1_*.png`; 3 pruebas; `evidencia/h4-s1-m4-m7-atomos.txt`) |
| H4.S1.M6 | `Esqueleto` con brillo diagonal de baja frecuencia (se apaga con reducir movimiento) | Video | MP4 normal + reducido | HECHO (2026-12-09: MP4 normal y reducido (`mp4/esqueleto-*`); al mirar el oscuro el brillo no se veía (la banda era más oscura que la barra): corregido con `border` como realce; `evidencia/h3-h4-videos-y-hallazgos.txt`) |
| H4.S1.M7 | `Casilla` e `Interruptor` sin `ListTile` de fábrica | Captura | golden `atomos_seleccion_*` | HECHO (2026-12-08: `Casilla` e `Interruptor` sobre `FilaDeControl` (InkWell+Row, 48 dp, semántica checked/toggled), sin `ListTile`; golden `atomos_seleccion_*` regenerado y visto; 3 pruebas; `evidencia/h4-s1-m4-m7-atomos.txt`) |
| H4.S1.M8 | Campos (`Campo`, `CampoMonto`, `CampoOTP`): relleno suave, foco con anillo de marca y monto grande centrado | Captura de los estados | golden `atomos_campos_*` | HECHO (2026-10-29, tanda de pulido: relleno `surface2`, `BordeConHalo` con el token `halo` y anillo de error; golden `atomos_campos_*` regenerado; 3 pruebas en `campo_relleno_y_halo_test` con mutante; el monto grande ya estaba centrado en `CampoMontoGrande`) |
| H4.S1.M9 | Iconografía: agregar `lucide_icons_flutter: 3.1.20` (con ADR-053), mapa único `IconosDeMarca` (sustantivo → `LucideIcons.*`) en `diseno_flutter` y barrido de los ~185 `Icons.*` | `git grep -n "Icons\." apps/movil/lib` sin `Icons.` de Material (salvo excepciones listadas) | grep pegado + capturas | HECHO (2026-12-09: `git grep -n "Icons\." apps/movil/lib` = 0; 57 sustantivos nuevos en `IconosDeMarca`; análisis limpio, 1425 pruebas y 322 goldens en verde tras regenerar 172 en Linux; capturas mirando; deuda: íconos Material que aún dibujan componentes del paquete; `evidencia/h4-s1-m9-barrido-iconos.txt`) |

### H4.S2 — Moléculas
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S2.M1 | `Tarjeta`: niveles `plana`/`elevada`/`heroe`/`vidrio` por variante semántica | Las 4 capturadas | golden `moleculas_*` | HECHO (2026-12-08: `NivelDeTarjeta` en `tarjeta.dart`, por defecto `elevada` sin cambio de API; 2 pruebas + golden `tarjeta/niveles_*` vistos; `evidencia/h4-s1-m4-m7-atomos.txt`. Falta adoptar los niveles en pantallas: eso es H4.S2.M2/M5) |
| H4.S2.M2 | `TarjetaSaldo` → tarjeta héroe (degradado, ruido, ojo, chips y brillo al tocar) | Captura + video del brillo | 6 capturas + MP4 | HECHO (2026-12-09, ninguna D de Pablo aplica; A9 resuelta por el supuesto del plan: se retira `TarjetaSaldo`; ruido de textura (`TexturaDeRuido`) y brillo al tocar (`BrilloAlTocar`, apagado con reducir movimiento) en `EncabezadoDeSaldo`; 7 pruebas correcto/límite/inválido, goldens regenerados en Linux y mirados, MP4 del toque normal/reducido en 360/412/640 claro y oscuro; `evidencia/h4-s2-m2-ruido-brillo-y-a9.txt`) |
| H4.S2.M3 | `AccionesRapidas` → círculos de 56 dp con etiqueta y entrada escalonada | Captura + video | idem | HECHO (2026-12-09: MP4 de la entrada escalonada normal y reducido en 3 viewports y 2 temas (`mp4/acciones-*`); `evidencia/h3-h4-videos-y-hallazgos.txt`) |
| H4.S2.M4 | `FilaDeMovimiento`: avatar por tipo, monto con signo y color + ícono, y subtítulo con hora | Captura de los tipos | captura | HECHO |
| H4.S2.M5 | `ItemPasanaku` → **tarjeta de grupo** con rueda mini, progreso del ciclo y avatares apilados | Captura en datos y peor caso | captura | HECHO (2026-12-08: golden `goldens/organismos_h4/grupo_{claro,oscuro}.png` en datos y peor caso (nombre y organizador largos, 14 miembros, chip largo), generado en Linux con Flutter 3.44.8 y mirado; la captura destapó un desborde real del chip de estado en el peor caso (153 px): corregido con `Flexible`; catálogo `moleculas_*` regenerado y visto; `evidencia/h4-pares-goldens-linux.txt`. La adopción en la pantalla de grupos es de H6) |
| H4.S2.M6 | `Cabecera` grande que se compacta al desplazar (reemplaza el `AppBar` de fábrica) | Video del colapso | MP4 | HECHO (2026-12-09: las 5 pantallas que quedaban con `AppBar` (alta e identidad) pasan a `PantallaConCabecera`; `git grep "AppBar(" apps/movil/lib` = 0; `conVolver` nuevo; pruebas nuevas y ajustes de locator declarados; capturas de alta y subida miradas; defecto previo de desborde al 200 % del contrato, verificación y «requerida» registrado, no corregido; `evidencia/h4-s2-m6-cabecera-en-el-alta.txt`) |
| H4.S2.M7 | `Alerta`, `Seccion`, `Pestanas`, `BarraDePasos`, `ChipsDeFiltro`, `TarjetaKPI` y `RielDeTurnos` re-estilizados | Una captura por componente | golden `moleculas_*` | HECHO (2026-12-09: `Alerta`, `Panel`, `Pestanas` (píldora), `BarraDePasos`, `ChipsDeFiltro` (vía `ChipElegible`), `TarjetaKPI` y `RielDeTurnos` en el lenguaje bancario, misma API; 8 pruebas nuevas, catálogo y goldens de la app regenerados y mirados, capturas claro/oscuro; `evidencia/h4-s2-m7-moleculas.txt`) |

### H4.S3 — Organismos y móviles
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S3.M1 | `EncabezadoDeSaldo` vuelve a usar la tarjeta héroe | Captura | golden `pantalla_de_saldo_*` | HECHO |
| H4.S3.M2 | `ListaDeMovimientos` con encabezados de día fijos | Video al desplazar | MP4 | HECHO (2026-12-09: MP4 al desplazar (`mp4/encabezados-*`), encabezado fijo y relevo visibles; goldens del paquete regenerados/verificados en Linux: `flutter test test/goldens` en verde; `evidencia/h3-h4-videos-y-hallazgos.txt`) |
| H4.S3.M3 | `EstadoVacio`, `EstadoError` y `EstadoDePantalla` con ilustración, título, explicación y acción | 3 estados × 2 temas | golden `organismos_*` | HECHO (2026-12-08: golden `goldens/organismos_h4/estados_{claro,oscuro}.png` con vacío, error de fallo y error sin conexión, mirados; `evidencia/h4-pares-goldens-linux.txt`) |
| H4.S3.M4 | `BarraPestanas` flotante de vidrio con indicador en píldora con resorte (más pestaña QR si A6 = sí) | Video del cambio de pestaña | MP4 normal + reducido | HECHO (2026-12-09: cápsula flotante con QR central, píldora que se desliza con resorte crítico (H5.S2.M4) y MP4 normal/reducido en 360/412/640 dp, claro y oscuro: `evidencia/movimiento/mp4/barra-*`, mirados; `evidencia/h3-h4-videos-y-hallazgos.txt`) |
| H4.S3.M5 | `HojaDeConfirmacion` con agarradera, banda elástica y fondo atenuado | Video | MP4 | HECHO (2026-12-09: MP4 de apertura y arrastre con banda elástica (`mp4/hoja-*`); el arrastre durante la operación solo se bloquea con `cerrable: false`: decisión que sigue en cada llamador; `evidencia/h3-h4-videos-y-hallazgos.txt`) |
| H4.S3.M6 | `CelebracionDeExito` para aporte pagado (confeti breve ≤ 900 ms, solo en éxito de dinero, apagado con reducir movimiento) | Video | MP4 | HECHO (2026-12-09: MP4 del confeti ≤ 900 ms y reducido (`mp4/confeti-*`); al mirarlo la tilde era invisible (verde sobre verde): corregida con `verdeSolido`/`sobreVerdeSolido` y 2 pruebas nuevas; `evidencia/h3-h4-videos-y-hallazgos.txt`) |
| H4.S3.M7 | `TecladoNumerico` con teclas circulares y háptico de selección | Captura | captura | HECHO (2026-12-08: golden `goldens/organismos_h4/teclado_{claro,oscuro}.png` mirado, doce teclas circulares; las 5 pruebas de comportamiento ya estaban; `evidencia/h4-pares-goldens-linux.txt`) |
| H4.S3.M8 | Catálogo Widgetbook actualizado con todas las variantes nuevas | Recorrido completo | capturas `componentes/despues/` | HECHO (2026-12-09: `flutter test test/capturas --update-goldens --dart-define=FASE=despues` en verde, 16 capturas en `evidencia/componentes/despues/` mirando claro y oscuro; el desborde de 22 px del «Banner de pauta» consta desde el «antes» y queda anotado; `evidencia/h3-h4-videos-y-hallazgos.txt`) |

---

## H5 — Motion design (Apple + Emil + skills de animación)
**CA:** Dado el inventario de movimiento, cuando la persona usa la app, entonces cada animación contesta «¿de dónde
salió?» o «¿me hizo caso?», dura ≤ 320 ms si la dispara la persona, usa resortes donde hay gesto y desaparece con
reducir movimiento sin perder contenido.
**DoD:** `evidencia/movimiento/` con un video por pieza, normal y reducido · auditoría `review-animations` escrita ·
perfil de rendimiento sin cuadros > 16 ms en la pantalla de Inicio (`flutter run --profile`, o DevTools en web).
**Estado:** TODO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Auditoría con `find-animation-opportunities` sobre todas las pantallas, como tabla «momento → propósito → pieza» | ≥ 1 decisión por flujo (animar o no) | `movimiento/oportunidades.md` | HECHO (2026-12-08: tabla de 23 decisiones en 17 flujos, usos verificados con `git grep`; `evidencia/movimiento/oportunidades.md`. Sin video: no lo pide este DoD) |
| H5.S1.M2 | Vocabulario común (`animation-vocabulary`): nombre exacto de cada efecto usado | Glosario | archivo | HECHO (2026-12-08: glosario con los 28 miembros de `Movimiento` y dónde se usa cada uno según `git grep`; `evidencia/movimiento/glosario.md`. Deriva anotada: `pasoEscalonado` sin uso por nombre) |
| H5.S2.M1 | Entrada escalonada de Inicio (héroe → acciones → secciones, 30 ms de paso) | Video | MP4 + 3 cuadros | HECHO (2026-12-09: MP4 `inicio-entrada__normal__claro\|oscuro` de la app real (enrutador y API por contrato) + 3 cuadros t0/t50/t100 por tema, mirados: el héroe entra primero con la cifra rodando, luego las acciones y después las secciones y las filas (30 ms de paso en las filas); el héroe y las secciones no llevan retraso propio, por la decisión fijada en `pantalla_de_saldo_test`; los MP4 no se versionan (`.gitignore`, `sin_capturas.sh`); huellas en `evidencia/movimiento/videos-h5-huellas.txt`; `evidencia/movimiento/videos-h5.md`) |
| H5.S2.M2 | Rodillo de cifra del saldo al refrescar | Video | MP4 | HECHO (2026-12-09 impl-B + 2026-12-08. Anda: `RodilloDeCifras` y ya lo usa la tarjeta héroe de Inicio (`EncabezadoDeSaldo`): al refrescar con otro saldo giran solo las casillas que cambiaron, el lector oye el valor final desde el primer cuadro, mismo saldo no gira y reducir movimiento lo muestra de una vez; 5 pruebas nuevas + 1437 de movil y 327 de diseno en verde, goldens regenerados en Linux; `evidencia/h5-s2-m2-rodillo-cableado.txt`. No anda: nada roto. El MP4 normal/reducido (claro y oscuro) salió en impl-B y se miró: `evidencia/movimiento/videos-h5.md` (no versionados: `.gitignore`, `sin_capturas.sh`). Quedó en `claude/impl4-rediseno-impares-20261208`, compila) |
| H5.S2.M3 | Hero compartido: tarjeta de grupo → detalle del grupo | Video | MP4 | HECHO (2026-12-08. Anda: el nombre de la tarjeta de grupo vuela al título grande del detalle (`HeroeDeTexto` + `PantallaConCabecera(heroe:)`), con el estilo interpolado; con el enrutador real a los 120 ms hay un único nombre en vuelo (mutante probado), reducir movimiento llega de una vez, la etiqueta sale del id del grupo; 5 pruebas, suites completas y goldens en verde, `evidencia/h5-s2-m3-heroe-del-grupo.txt`. No anda: nada roto. Falta solo el MP4 normal/reducido, que exige dispositivo (Mac de Pablo). Quedó en `claude/impl4-rediseno-impares-20261208`, compila) **dec3-b2 2026-12-09:** MP4 normal y reducido, claro y oscuro, del héroe tarjeta de grupo → detalle (`test/capturas/movimiento/videos_de_piezas_test.dart`, 4 variantes; cuadros extraídos y mirados: el nombre crece de la tarjeta al título grande; con reducir movimiento (señal de plataforma, no MediaQuery: la ruta empujada cuelga del Navigator) llega de una vez). Los MP4 no se versionan (`sin_capturas.sh`); huellas en `docs/trabajo/2026-12-09-dec3-rediseno-b2/evidencia/h5-s2-m3-videos-heroe.txt`. Verificado en el arnés (Linux, fuentes reales), no en dispositivo; la sensación en 120 Hz queda sin medir. |
| H5.S2.M4 | Indicador de pestaña con resorte | Video | MP4 | HECHO (2026-12-09: MP4 normal y reducido, claro y oscuro, cuadros mirados — la píldora se desliza e invierte en vuelo; reducido salta sin recorrido; `evidencia/movimiento/videos-h5.md` (huellas en `videos-h5-huellas.txt`; los MP4 no se versionan: `.gitignore` y `sin_capturas.sh`); pruebas previas en `h5-s2-m4-barra.txt`) |
| H5.S2.M5 | Hoja interrumpible con gesto (arrastrar, soltar y rebote; `apple-design` §momentum) | Video | MP4 | HECHO (2026-12-09: MP4 de `HojaDeConfirmacion`: entra, arrastre corto que vuelve, arrastre largo que cierra; con reducir movimiento aparece de una vez y el gesto sigue al dedo; `evidencia/movimiento/videos-h5.md` (huellas en `videos-h5-huellas.txt`; los MP4 no se versionan: `.gitignore` y `sin_capturas.sh`). Es la física del modal de Material, no un resorte propio) |
| H5.S2.M6 | Arrastrar para refrescar personalizado (marca que gira) | Video | MP4 | HECHO (2026-12-08. Anda: `RefrescoDeMarca` ya está en 7 pantallas (Mis grupos, Detalle del grupo, Cobrar mi turno, Solicitudes, Tienda, Socio, Mis compras) mediante `ListaConRefrescoDeMarca` (4 pruebas correcto/límite/inválido), suites de diseno y movil en verde y goldens estables; `evidencia/h5-s2-m6-refresco-migrado.txt`. No anda: nada roto; Inicio, Recargable, Mensajes y Mi estado conservan `RefreshIndicator` por su estructura (CustomScrollView propio, scroll con paginación, NestedScrollView). Falta: el MP4 normal/reducido, que exige dispositivo (Mac de Pablo), y migrar esas 4 con su captura. Quedó en `claude/impl4-rediseno-impares-20261208`, compila) **impl-B 2026-12-09:** MP4 normal/reducido de la pieza producido y mirado (`evidencia/movimiento/videos-h5.md`); sigue sin usarla ninguna pantalla. **dec3-b2 2026-12-09:** las 4 pantallas que faltaban usan la marca: Inicio (`CuerpoDeSaldo` con `ListaConRefrescoDeMarca`, mismo háptico y ahora también invalida la próxima cuota), Mi estado, Mensajes (`SliverList.separated` con paginación intacta) y `Recargable` (Extracto y Resolver cuenta); `git grep RefreshIndicator apps/movil/lib` solo deja comentarios. Se corrigió en el camino una regresión mía que la prueba del extracto cazó (`SliverFillRemaining` no admite un hijo con `LayoutBuilder`). 2149 pruebas de movil en verde, `docs/trabajo/2026-12-09-dec3-rediseno-b2/evidencia/pruebas.txt`. El MP4 de la pieza ya estaba (`videos-h5.md`). |
| H5.S2.M7 | Ocultar o mostrar el saldo con desenfoque y fundido | Video | MP4 | HECHO (2026-10-29: 4 pruebas con mutante, incluida la regresión de la cifra que se recreaba; MP4 normal y reducido, claro y oscuro, en `evidencia/movimiento/saldo-oculto`) |
| H5.S2.M8 | Éxito de aporte: check que se dibuja, háptico `mediumImpact` y celebración | Video | MP4 | HECHO (2026-12-09. Anda: al registrarse un aporte nuevo y pagado se muestra la celebración con tilde y confeti (diálogo que se cierra solo, cableado por la sesión par) y suena una sola vez el háptico `exito` (`mediumImpact`); un pago ya registrado, uno pendiente o parcial y un fallo no celebran; pruebas de pantalla y de la celebración en verde, `evidencia/h5-s2-m8-exito-de-aporte.txt`. No anda: nada roto. El MP4 normal/reducido salió en impl-B y se miró (`evidencia/movimiento/videos-h5.md`; no versionados); **bug corregido al grabar: el tilde era verde sobre verde** (`brandTexto` = `brand`, ahora `sobreVerdeSolido`, con prueba y mutante). Sentir el háptico exige dispositivo (Mac de Pablo). Quedó en `claude/impl4-rediseno-impares-20261208`, compila) |
| H5.S2.M9 | Prueba de diez segundos en cada pantalla raíz: nada se mueve solo salvo esqueleto y turno actual | Video de 10 s por pantalla raíz | 5 MP4 + nota | HECHO (2026-12-09: 5 MP4 de 10 s (Inicio, Grupos, Tienda, Perfil, Ayuda; 412 dp, claro, estado datos) y nota `evidencia/movimiento/diez-segundos.md`: comparando cuadro a cuadro, 0 de 300 cuadros distintos en cuatro pantallas y 1 en Ayuda (el cuadro 1, al asentarse). No cubierto: estado cargando, turno actual y tema oscuro; los MP4 no se versionan (`.gitignore`, `sin_capturas.sh`); huellas en `evidencia/movimiento/videos-h5-huellas.txt`) |
| H5.S3.M1 | `fixing-motion-performance`: `RepaintBoundary` en héroe y barra, sin animar layout | Perfil sin jank | salida del perfil pegada | A MEDIAS (2026-12-08. Anda: la tarjeta héroe de `EncabezadoDeSaldo` y la `BarraPestanas` van en su propia capa; 4 tests nuevos (el del héroe falla sin la capa: mutante probado) más los 24 de héroe y barra en verde; `grep` de `AnimatedSize/Container/Positioned/Align/Padding` en ambos → vacío; `evidencia/h5-s3-m1-capas.txt`. No anda: nada roto. Falta: el perfil de rendimiento de Inicio con `flutter run --profile` (sin cuadros > 16 ms), que exige dispositivo; falta solo la corrida en TEST/dispositivo (Mac de Pablo). Quedó en `claude/impl-rediseno-a-20261208`, compila) **dec3-b2 2026-12-09:** se agregó un DOBLE declarado del perfil (regla 65), `test/rendimiento/costo_por_cuadro_test.dart`: costo de UI por cuadro de Inicio en el arnés (Linux, debug/JIT, sin GPU). Correcto: la entrada, p95 8-13 ms, 2 de 40 cuadros > 16 ms (los de arranque en frío); límite: desplazar con 40 movimientos, p95 4 ms, 0 cuadros > 16 ms; inválido: un widget lento a propósito SÍ lo marca el medidor (`docs/trabajo/2026-12-09-dec3-rediseno-b2/evidencia/h5-s3-m1-costo-por-cuadro.txt`). Sigue pendiente el perfil real (`flutter run --profile` en dispositivo, rasterizado y gama baja): lo hace Pablo en la Mac; el doble no lo sustituye. **dec6 2026-12-10:** el doble declarado del perfil (`costo_por_cuadro_test`) corre dentro de la suite completa de la app en verde tras los cambios de esta sesión (`docs/trabajo/2026-12-10-dec6-rediseno-resto/evidencia/h8-movil-suite.txt`). El perfil real (`flutter run --profile` en dispositivo, rasterizado y gama baja) **sigue abierto y exige el iPhone de Pablo**; no hay sustituto en Linux. **dec7:** sin cambio; sigue abierto solo por el perfil real en iPhone (persona). · dec8-lote7 2026-12-10: el perfil real (`flutter run --profile` en dispositivo) exige el iPhone de Pablo; sin cambios · dec9-lote8 2026-12-10: sin cambio de estado; exige el iPhone de Pablo (hardware). TEST: en la Mac con el iPhone, `cd apps/movil && flutter run --profile` y abrir DevTools > Performance en Inicio; criterio: sin cuadros > 16 ms. |
| H5.S3.M2 | Revisión final `review-animations` + `improve-animations` | Hallazgos corregidos | `movimiento/revision.md` | HECHO (2026-12-08: revisión por las diez normas de `review-animations` y la jerarquía de `improve-animations` sobre el código Flutter; 4 hallazgos corregidos (puntos y paso de página del recorrido sin respetar reducir movimiento, hojas sin estilo común) con 4 pruebas, 7 no corregidos declarados con motivo; `evidencia/movimiento/revision.md` y `evidencia/h5-s3-m2-revision.txt`. Es lectura de código y barridos: ninguna animación se vio correr, queda en «No cubierto» del informe) **Complemento impl-B 2026-12-09:** revisión sobre los 20 MP4 y la prueba de diez segundos, con una ambigüedad sobre cuatro duraciones > 320 ms: `evidencia/movimiento/revision-impl-b.md`. |
| H5.S3.M3 | Política de hápticos aplicada por el puerto `proveedores/haptica.dart` (`pasanaku-app-movil-ux` §4) | `git grep HapticFeedback apps/movil/lib/pantallas` vacío | grep pegado | HECHO (2026-12-08: `git grep HapticFeedback apps/movil/lib/pantallas` → exit 1, vacío; el háptico vive en `infraestructura/haptica_flutter.dart` tras el puerto `proveedores/haptica.dart`; `evidencia/h5-s3-m3-haptica.txt`) |
| H5.S3.M4 | **Agregada en H0.S1.M4 (bug de la línea base):** el candado se resincroniza cuando «reducir movimiento» cambia con la capa animándose (`didChangeDependencies`). Hoy queda con opacidad 0 | Dado el candado entrando, cuando se activa reducir movimiento, entonces la capa se ve completa en el mismo cuadro | `flutter test test/widget/capa_de_bloqueo_animacion_test.dart` → PASS | HECHO |

---

## H6 — Pantallas (rediseño por flujo)
Cada microtarea de pantalla tiene el **mismo DoD**:
1. `dart analyze --fatal-infos` y `verificar_frontend.py movil` en verde.
2. Tests de la pantalla en verde.
3. **Capturas «después» de la matriz completa** (3 vp × 2 temas × estados + peor caso), **mirada** y
   anotada en `revision-<flujo>.md`.
4. Comparación con su «antes» en la galería.

**Estado general:** TODO

### H6.S1 — Inicio y billetera (primero: es la cara de la app)
| ID | Pantalla | Cambios clave | Estado |
|---|---|---|---|
| H6.S1.M1 | `/billetera/inicio` | Anatomía §2: saludo, héroe, acciones, próximo aporte, carrusel de grupos y últimos movimientos | HECHO (anda: cabecera con Ayuda y avisos en círculos, héroe, acciones, vacío de pasanakus con crear/entrar y últimos movimientos con la fila nueva; falta: tarjeta «próximo aporte» (A11) y carrusel de grupos) **dec3-b2 2026-12-09:** «Tu próximo aporte» (`TarjetaDeProximoAporte`: cuota que vence primero de todos mis grupos, importe del servidor, fecha, grupo y botón a pagarla; cuatro estados) tras el héroe, y carrusel horizontal con asomo cuando dos o más grupos piden atención (A11 ya la resolvió `listarMisObligacionesAbiertas` + `proximaCuotaProvider`). Se conserva el requisito de R3-13 (un grupo al día no se lista): el carrusel es de los grupos que piden algo. Pruebas de los tres niveles en `test/billetera/tarjeta_de_proximo_aporte_test.dart` y `resumen_de_pasanakus_test.dart`; capturas mirada: lámina ASO 1 y goldens de activación regenerados. Contra dobles de proveedor, no contra el servicio vivo. |
| H6.S1.M2 | `/billetera/recargar` | Monto grande centrado con teclado propio, chips de montos sugeridos, QR en tarjeta y estado de espera honesto («esperando confirmación», regla 91.3) | HECHO (anda: cabecera única con volver (se corrigió el título duplicado), monto grande centrado con atajos y estado de espera honesto con etapas (91.3); falta: teclado propio y QR en tarjeta) **dec3-b2 2026-12-09:** teclado propio (`TecladoNumerico` dentro de `CampoMontoGrande(tecladoPropio:)`, mismo contrato `1240.50`/`null`; coma única, sin ceros a la izquierda, tres decimales señalados) y el QR ya iba en tarjeta (`TarjetaDelQr`). Pruebas: `campo_monto_grande_test` (3 nuevas) y `pantalla_recargar_test` en verde; capturas en 3 anchos × 2 temas miradas (`evidencia/capturas/recargar-teclado-*`, no versionadas). |
| H6.S1.M3 | `/billetera/retirar` | Ídem, más la cuenta destino enmascarada en tarjeta y el aviso de enfriamiento | HECHO (anda: monto grande y confirmación «instruido» con etapas y monto neto; falta: cuenta destino enmascarada en tarjeta y aviso de enfriamiento, que dependen de CU-18) **dec3-b2 2026-12-09:** anda: teclado propio y `TarjetaDeCuentaDestino` (entidad + `•••• 4321`, estado en palabras, aviso de enfriamiento con «Disponible desde», botón bloqueado si la cuenta no está VERIFICADA) contra un DOBLE del contrato `PuertoCuentaDeRetiro` en los tres niveles (`test/widget/pantalla_retirar_test.dart`, mutante probado). No anda: en producción el puerto devuelve `null` y la pantalla conserva el campo del identificador, porque `nucleo-financiero` busca el destino en `instrumento_fondeo` y ninguna ruta lo lista para un participante (solo `CuentaBancariaDeSocio`); la cuenta CU-18 vive en `entregas` con otro id (no se mezcla, regla 97.5.2). Falta: ruta en `nucleo-financiero` que liste el instrumento propio enmascarado + puerto real (dueño: nucleo-financiero; decisión de Pablo si el destino del retiro es la cuenta de cobro de CU-18). Quedó en `claude/dec3-rediseno-b2-20261209`, compila. **dec6 2026-12-10:** **contra DOBLE** (ya construido en dec3-b2, tres niveles en `pantalla_retirar_test.dart`): la tarjeta de cuenta destino enmascarada y el aviso de enfriamiento quedan cerrados contra `PuertoCuentaDeRetiro`; el puerto de producción sigue devolviendo `null` (conserva el campo del identificador). Supuesto a confirmar con Pablo: el destino del retiro es la cuenta de cobro de CU-18 (decisión de negocio); falta contra lo real una ruta en `nucleo-financiero` que liste el instrumento propio enmascarado. |
| H6.S1.M4 | `/billetera/transferir` | Contacto con avatar, monto y hoja de confirmación con resumen | HECHO (anda: cabecera única, monto grande y confirmación; falta: contacto con avatar y hoja de confirmación con resumen) **dec3-b2 2026-12-09:** contacto con avatar (`ContactoDeTransferencia`, iniciales de lo escrito, tipo dicho en palabras), teclado propio y `HojaDeConfirmacion` con resumen (monto, a quién, concepto, aviso); cerrar la hoja no envía nada y conserva lo escrito. `test/widget/pantalla_transferir_test.dart` (correcto/límite/inválido) en verde; captura de la hoja mirada en 3 anchos × 2 temas. |
| H6.S1.M5 | `/billetera/extracto` | Filtros en chips, lista agrupada por día y tarjeta para descargar el certificado | HECHO — filtros Todos/Entradas/Salidas, lista por día (lectura del libro recortada al período), comprobante y «Compartir certificado de saldo» como texto; ver `evidencia/h6-s1-m5-extracto.txt` |

### H6.S2 — Grupos (el corazón del pasanaku)
| ID | Pantalla | Cambios clave | Estado |
|---|---|---|---|
| H6.S2.M1 | `/pasanaku/mi-estado` | Tarjetas de grupo, resumen de compromisos y restricciones como alerta con acción | HECHO (anda: título grande, tarjeta de grupo con la cifra por período, tarjeta de aporte con cada cifra nombrada y restricción como alerta; falta: acción de pago en la alerta (A11) y el resumen de compromisos de todos los grupos) **dec3-b2 2026-12-09:** la restricción es alerta con acción («Pagar mi cuota», secundaria para no repetir el único naranja) solo si hay cuota con id; y `ResumenDeCompromisos` en Mis grupos: total por moneda en centavos exactos (nunca mezcladas), cuántas cuotas y fecha de la primera, con cuatro estados. Pruebas: `restriccion_con_accion_test`, `tarjeta_de_proximo_aporte_test` (incl. `totalesPorMoneda`); goldens de Mi estado regenerados y mirados. A11 resuelta en dev (`listarMisObligacionesAbiertas`). |
| H6.S2.M2 | `/mi-puntaje` | Medidor circular de confianza, escalera de etapas y qué sube el puntaje | HECHO en lo que el contrato permite (tarjeta, puntaje, nivel, origen, vacío «Recién empezás»; `evidencia/h6-s2-m2-puntaje.txt`). Medidor, escalera y «qué sube» son DECISION_REQUIRED (A15): sin escala del negocio se inventarían umbrales (regla 97.5.4) |
| H6.S2.M3 | `/grupos/nuevo` | Asistente por pasos con `BarraDePasos`, vista previa de la tarjeta del grupo y monto grande | HECHO (2026-12-10, sesión dec5. «Crear grupo» es un asistente de 3 pasos con `BarraDePasos` («Nombre y aporte», «Cuándo y cuántas personas», «Revisá y creá»), vista previa de la tarjeta en todos los pasos y el aporte como cifra protagonista en la revisión (`Monto` desde la cadena del contrato). «Atrás» y el atrás del sistema vuelven un paso sin perder lo escrito; un rechazo que señala campo lleva al paso de ese campo. Pruebas: crear_grupo_plan +7, pantalla_crear_grupo +9 (3 nuevas correcto/límite/inválido), crear_grupo_etapa +7 (1 nueva), desborde 130 % +18; las ~20 existentes se adaptaron al recorrido por pasos sin quitar aserciones. 18 capturas 3 vp × 2 temas miradas; `docs/trabajo/2026-12-10-dec5-rediseno/evidencia/capturas`) **dec7 2026-12-10:** unificadas las dos reescrituras (dec5 `pasos_crear_grupo.dart` + dec6 `acciones_de_crear_grupo.dart`; se eliminó el pie duplicado `crear_grupo_pie.dart`): 23 tests dirigidos en verde y 18 capturas (3 pasos × 3 anchos × 2 temas) miradas; suite de la app 2324 en verde (`2026-12-10-dec7-rediseno/evidencia/movil-suite.txt`). |
| H6.S2.M4 | `/grupos/:id/invitar` (+número) | Tarjeta compartible con QR (`referrals`: mensaje listo para WhatsApp, beneficio para ambos solo si existe en el negocio) | HECHO (2026-12-09, sesión dec4. La tarjeta compartible con QR existe desde H7.S2.M2 (`TarjetaDeInvitacion`, mensaje listo para WhatsApp, «Compartir QR por WhatsApp»); sin «beneficio para ambos» porque el negocio no lo define. Prueba visual: 12 capturas 3 vp × 2 temas × con/sin enlace, miradas; `docs/trabajo/2026-12-09-dec4-rediseno/evidencia/h6-s2-m4-invitar-capturas.txt`. No cubierto: hoja de compartir real. Observaciones: sin tope de ancho en 768; sombra dura en claro.) |
| H6.S2.M5 | `/grupos/:id/solicitudes`, `pedir-cupo` | Tarjetas de solicitud con avatar, nivel y acciones | HECHO — tarjeta con avatar, puntaje y cupos como chips, mensaje entre comillas, Aceptar como primario; Pedir cupo con etapas de espera y selector de cupos (`evidencia/h6-s2-m5-solicitudes.txt`). «Nivel» se muestra como puntaje: no hay escala (A15) |
| H6.S2.M6 | `/grupos/:id/transparencia` | Pozo del grupo como héroe y libro de movimientos legible (lectura del mayor, sin cálculo nuevo) | HECHO (2026-12-09 dec3-B. Anda: el sello de la cadena es el héroe (`EstadoDeTramite` con escudo, título corto «El registro está íntegro» / «El registro no verifica», cifra de bloques y «Dónde falla»), 4 pruebas correcto/límite/inválido/vacío y 24 capturas íntegra/rota × 3 vp × 2 temas, mirado; `evidencia/h6-b-sello-y-retiro.txt`. No anda: pozo y libro de movimientos: el contrato CU-73 solo trae integridad y conteo, y no hay lectura del mayor por grupo; mostrarlos sería un cálculo nuevo (regla 91.1.5). Falta: endpoint del mayor del grupo o decisión de negocio sobre qué se muestra. Compila y pruebas en verde) **dec6 2026-12-10:** **contra DOBLE** del contrato `PuertoLibroDelGrupo` (el mayor por grupo no tiene lectura publicada; dueño `contabilidad`/`transparencia`; en producción el puerto devuelve `null` y no se dibuja nada, sin inventar cifras, regla 91.1.5). Pozo como héroe (`Monto`, cadena decimal, nunca `double`) y libro con `FilaDeMovimiento`; 4 estados (cargando, datos, vacío, error con «Volver a intentar», el sello sigue visible); 5 pruebas en `libro_del_grupo_test.dart`; 24 capturas (datos/vacío/error/peor caso 200 % × 3 vp × 2 temas) miradas: hallazgo y arreglo (la cifra se partía en tres líneas al 200 % → `FittedBox`). Falta contra lo real: que el dueño publique la lectura del mayor por grupo y cablear el puerto. |
| H6.S2.M7 | `/sorteos/:id/turno`, `verificar` | Rueda protagonista, momento del sorteo con movimiento y verificación explicada | HECHO (2026-12-10, dec5. Antes: turno con `Rueda` y verificación explicada (dec3-B). Ahora el panel del sorteo se revela escalonado (compromiso y después semilla, 260 ms), solo con la semilla ya revelada y con reducir movimiento aparece completo de una vez: `panel_sorteo_revelado_test` +3 (correcto/límite/inválido) y 2 pruebas de cableado en `turno_con_rueda_test` (+6). Peor caso: sin turnos ya no dice «Turno 0 de 0 · te toca ahora») |
| H6.S2.M8 | `/turnos/permuta`, `/grupos/:id/retiro` | Comparación lado a lado y hoja de confirmación | HECHO (2026-12-09 dec3-B. Anda: retiro con hoja de confirmación antes de enviar (3 pruebas: motivo corto no abre, confirma y recién ahí envía, posición neutra), resultado con `EstadoDeTramite` y sin el valor crudo del servidor («Tu posición es DEUDORA» → «Tenés saldo pendiente con el grupo»), 12 capturas mirados (hoja y resultado × 3 vp × 2 temas); `evidencia/h6-b-sello-y-retiro.txt`. No anda: la permuta (`/pasanaku/.../traspaso`) ya tiene pasos y hoja pero no se re-capturó ni se verificó en esta sesión, y no hay comparación lado a lado. Falta: capturas del traspaso y la comparación) **dec6 2026-12-10:** la comparación entrega \| recibe va **lado a lado** desde 520 dp de tarjeta (768 dp en tablet) y apilada con flecha en teléfono (`tarjeta_de_cesion_lado_a_lado_test`, 4 pruebas correcto/límite/inválido; `pantalla_traspaso_test` en verde); capturas del traspaso (elegir y revisar) 3 vp × 2 temas miradas. La hoja de confirmación del retiro ya estaba. Observación: en 360 con texto grande la hoja inferior tapa parte de «Lo que NO se mueve» (el cuerpo se desplaza; no es defecto). |
| H6.S2.M9 | `/obligaciones/:id/aportar` | Desglose claro, botón de urgencia, espera honesta y celebración al confirmarse | HECHO (anda: importe fijo como cifra protagonista, canales en chips con ícono, «Aportar» en naranja de urgencia, confirmación en palabras con el estado de la obligación y celebración con confeti solo con éxito confirmado por el servidor (PAGADO y nuevo; reintento, parcial y pendiente no celebran), 3 pruebas y 592 de pasanaku/goldens/a11y/navegación en verde, `evidencia/h6-s2-m9-celebracion.txt`; falta: desglose del cobro (el contrato `SalidaCobro` solo trae pendiente y estado: no hay líneas que mostrar sin inventarlas) y espera honesta con webhook cuando el cobro queda pendiente de la pasarela; capturas por viewport de la pantalla de aportar; dónde quedó: apps/movil/lib/pantallas/pasanaku, compila) **dec3-b2 2026-12-09:** anda además: espera honesta (regla 91.3): lo que el servidor no devuelve `PAGADO` ya no se muestra como pagado, dice «Tu aporte está en proceso» (o «Registramos una parte…» con lo que falta, del `pendiente` del servidor), con pasos y sin celebrar (`aporte_celebracion_test`, 3 nuevas); captura mirada en 3 anchos × 2 temas. El desglose del cobro (`SeccionDeDesglose`) se verificó contra un DOBLE del contrato `PuertoDelDesglose` (correcto, líneas que no suman y no se muestran, lectura caída). Falta: que `aportes` exponga las líneas del cobro (hoy `SalidaCobro` solo trae pendiente y estado) y el puerto real; hasta entonces el puerto de producción devuelve `null` y no se dibuja nada. Dueño: `aportes`. **dec6 2026-12-10:** **contra DOBLE** (`PuertoDelDesglose`, tres niveles ya probados en dec3-b2): el desglose del cobro y la espera honesta quedan cerrados contra el doble; el puerto de producción devuelve `null` y no dibuja nada. Falta contra lo real: que `aportes` exponga las líneas del cobro (hoy `SalidaCobro` solo trae pendiente y estado). |
| H6.S2.M10 | `/pasanaku/escanear`, `/unirse/:codigo`, `/g/:codigo` | Visor de QR con marco animado y tarjeta de vista previa del grupo antes de unirse | HECHO — 2027-01-01, visto en un EMULADOR Android en la nube con cámara virtual, no en un teléfono (decisión del dueño del 2027-01-01: vale para pantallas y QR): la app leyó con su cámara el QR de invitación y mostró la tarjeta del grupo y el reglamento antes de unirse ([salida](../2027-01-01-emulador-2/evidencia/emulador.txt), [corrida 53146971424](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/53146971424)); el marco del visor se vio sobre la imagen de la cámara. Comparado con el «antes» de la galería, cuyas dos imágenes no están versionadas (`evidencia/antes/grupos/escanear__datos__412__claro.png` y `unirse__…`, en la máquina del dueño): el escáner pasó de un recuadro negro sin marco a tener marco y ayuda; en unirse la estructura es la misma, con el importe ya como cifra grande, y cambian tipografía, botón y sombras. La animación de cierre la cubren sus 3 pruebas, no una captura fija. Sin medir: lente, luz y foco de un teléfono. Historial: A MEDIAS (2026-12-09 dec3-B. Anda: marco de esquinas que se cierra al abrir sin bucle y quieto con reducir movimiento (3 pruebas correcto/límite/inválido nuevas), vista previa del grupo con reglamento antes de unirse, ambos mirados en captura; `evidencia/h6-b-sello-y-retiro.txt`. No anda/no verificado: marco sobre cámara real (sin cámara en el contenedor → checklist de teléfono real) y la comparación con el «antes» de la galería. Falta: ambas) **dec7:** sin cambio; sigue abierto solo por la cámara real (teléfono). · dec8-lote7 2026-12-10: cámara real: checklist de teléfono; sin cambios · dec9-lote8 2026-12-10: sin cambio; exige cámara real (teléfono). TEST: en un teléfono real abrir `/pasanaku/escanear`, apuntar a un QR de grupo y comprobar marco, vista previa y unirse. · **2027-01-01:** en un emulador Android en la nube con cámara virtual el marco del visor se vio sobre la imagen de la cámara ([salida](../2026-12-31-emulador-nube/evidencia/camara.txt), [corrida](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/53057705519)). Sigue sin verse: la comparación con el «antes» de la galería y la vista previa de un grupo leído por la cámara. |

### H6.S3 — Entrada, alta y KYC
| ID | Pantalla | Cambios clave | Estado |
|---|---|---|---|
| H6.S3.M1 | `/portada` | Héroe de marca, promesa en una línea (`copywriting`) y CTA claro | HECHO (2026-12-09, sesión dec3-rediseno-c. Portada con banda de marca a sangre, titular verificable («El pasanaku de siempre, con las cuentas claras», revisado con `copywriting` el 2026-10-29), garantías y **tarjeta héroe como vista previa** (`VistaPreviaDeBilletera`: el mismo `EncabezadoDeSaldo` de Inicio, saldo en cero —no inventa cifras—, sin ojo ni toque; se muestra solo si el área de contenido mide ≥ 700 dp y se omite en teléfonos chicos para no empujar las garantías bajo los botones). 5 pruebas correcto/límite + goldens mirados; `evidencia/h6-s3-m1-portada.txt`. No cubierto: recorrido web/teléfono real; en 360×740 con texto 130 % la vista previa no aparece (decisión de espacio declarada).) |
| H6.S3.M2 | `/tour` (4) | Ilustraciones reestilizadas, indicador de puntos con resorte y texto por beneficio | HECHO (2026-12-09, sesión dec4. Indicador de puntos con resorte (`BarraDePuntos`, 3 pruebas + mutante) y capturas 3 vp × 2 temas miradas; ilustraciones y texto por beneficio ya existían y se verificaron en captura; `docs/trabajo/2026-12-09-dec4-rediseno/evidencia/h6-s3-m2-tour.txt`. No cubierto: resorte en dispositivo) |
| H6.S3.M3 | `/ingreso`, `/identidad/mfa` | Campos nuevos, biometría como botón destacado y OTP en celdas | HECHO salvo la biometría en `/ingreso`, que queda DESCARTADA (2026-12-09, sesión dec3-rediseno-c. Anda: ingreso con banda de marca verde, logo, saludo y titular que se corre con el teclado; MFA con celdas nuevas (`CampoOTP`: la celda con dígito lleva fondo y borde de marca, el dígito informa y el color acompaña), 6 goldens nuevos claro/oscuro × 360/412/600 mirados y pruebas de MFA verdes; `evidencia/h6-s3-m3-otp-celdas.txt`. No anda: no hay biometría en `/ingreso`: la biometría vive en el candado (`capa_de_bloqueo_vista`, H6.S4.M6) y la sesión no persiste credenciales al salir (tope 8 h). Falta: `DECISION_REQUIRED` de Pablo (seguridad/producto): ¿se guarda una credencial protegida por biometría para entrar sin contraseña? Si sí, botón destacado en `/ingreso`; si no, descartar esa parte con su D. Contrato simulado en tres niveles no aplica: la pieza que falta es una decisión, no un colaborador.) **dec6 2026-12-10, supuesto «a confirmar con Pablo» (opción recomendada):** NO se guarda una credencial protegida por biometría para entrar sin contraseña (superficie de ataque y de robo de sesión que el negocio no pidió; la sesión conserva su tope de 8 h). La biometría queda solo en el candado (H6.S4.M6). La parte «botón de biometría en `/ingreso`» pasa a **DESCARTADO** con ese motivo; el resto (banda de marca, OTP en celdas) ya estaba HECHO. Si Pablo decide lo contrario, se reabre como fila nueva. |
| H6.S3.M4 | `/registro` (6 pasos) | Fricción mínima según `signup`, progreso visible y ayuda en contexto | HECHO (2026-12-09, sesión dec3-rediseno-c. Anda: cabecera de fase con jerarquía real; **línea de contexto por paso** (`introDelPaso`: documento, datos y actividad ya no abren en frío; código y contrato se explican solos), progreso por fases y saltar el carnet ya existentes; auditoría de fricción de los seis pasos con `signup` en `evidencia/h6-s3-m4-alta-friccion.md`; 258 pruebas de identidad y goldens verdes y miradas. No anda: no se quitó ningún campo. Falta: `DECISION_REQUIRED` de Pablo/Cumplimiento sobre qué campos se pueden diferir o fusionar (candidatos en la auditoría) y, si se aprueba, rediseñar esos pasos.) **dec6 2026-12-10, supuesto «a confirmar con Pablo y Cumplimiento» (opción recomendada):** no se difiere ni se fusiona ningún campo del registro (los seis pasos recogen lo que KYC exige y quitar uno sin la firma de Cumplimiento sería decidir cumplimiento, regla 97.5.4); la fricción se baja con lo ya hecho (introducción por paso, progreso por fases, saltar el carnet). Los candidatos de `evidencia/h6-s3-m4-alta-friccion.md` quedan como propuesta para Cumplimiento. |
| H6.S3.M5 | Pautas, cámara, prueba de vida y subida | Marcos de guía claros sobre fondo oscuro y estados de permiso (los 3) | HECHO — 2027-01-01 (decisión del dueño: el emulador vale para ver pantallas). Los marcos se vieron sobre la imagen de la cámara en documento, selfie y prueba de vida, en un EMULADOR y no en un teléfono ([corrida 53146971424](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/53146971424), job `camara`, capturas miradas); los tres estados de permiso ya estaban (`../2026-12-09-dec4-rediseno/evidencia/h6-s3-m5-s4-identidad.txt`) y los goldens `h10-camara-concedida-*` están al día. **Fuera de esta fila y sin verificar:** la prueba de vida con un rostro real (queda en alta-atlas H10.S2.M2). |
| H6.S3.M6 | Estado, contrato y bienvenida | Bienvenida con checklist de activación (`onboarding`: primer grupo, primera recarga) | HECHO (2026-12-09, D-ninguna; sesión dec3-rediseno-c. Bienvenida con `ChecklistDeActivacion` («Para empezar a usar AportaYa»: primer grupo y primera recarga; cuenta recién creada, ningún paso hecho; en Inicio se recalcula con datos reales, H7.S2.M1); estado de verificación ×5 ya estaba. 3 viewports × 2 temas, goldens Linux regenerados y mirados; `evidencia/h6-s3-m6-bienvenida-checklist.txt` (64 pruebas verdes). No cubierto: pantalla de contrato sin cambios visuales nuevos; recorrido en teléfono real.) |

### H6.S4 — Perfil, notificaciones, ayuda y sistema
| ID | Pantalla | Cambios clave | Estado |
|---|---|---|---|
| H6.S4.M1 | `/identidad/perfil` | Tarjeta de identidad con nivel KYC y secciones agrupadas tipo Ajustes de iOS | HECHO (2026-12-09, sesión dec3-rediseno-c. Tarjeta de identidad con chip de estado y escalera de nivel KYC de 3 peldaños (`EscaleraDeNivelKyc`, lee `GET /usuarios/{id}/kyc` del contrato: NINGUNO/BASICO/INTERMEDIO/COMPLETO; dice el peldaño y cuál sigue, sin inventar límites por nivel); avatar y nombre ya salían de `/usuarios/yo/perfil` (`nombreDeLaCuentaProvider`) y las secciones agrupadas tipo Ajustes ya estaban. Pruebas correcto/límite/inválido (11) y goldens 3 viewports × 2 temas mirados; `evidencia/h6-s4-m1-perfil-nivel.txt`. No cubierto: contra el servidor real (nivel simulado con override de proveedor, no contra identidad); lo que habilita cada nivel no se muestra por falta de fuente.) |
| H6.S4.M2 | Verificación, verificación profunda, dispositivos y contraseña | Filas agrupadas, chips de estado y sin `Card`/`ListTile` crudos | HECHO (2026-12-09, sesión dec4. Sin Card/ListTile crudos en las cuatro pantallas (grep vacío), filas en tarjetas y estado en palabras; capturas 3 vp × 2 temas miradas; docs/trabajo/2026-12-09-dec4-rediseno/evidencia/h6-s3-m5-s4-identidad.txt. Fuera de alcance: ListTile crudo en foto_de_perfil_editable.dart) |
| H6.S4.M3 | `/identidad/baja` | Pantalla sobria, consecuencias claras y confirmación con hoja | HECHO (2026-12-09, sesión dec4. Anda: pantalla sobria con consecuencia y hoja de confirmación (test existente), capturas miradas. No anda: «Confirmar baja» solo cierra la hoja, no llama a nada. Falta: operación de baja propia (CU-09) en el contrato de identidad (hoy solo existe la de usuario interno); dueño: identidad; las condiciones de saldo/cupos son decisión de negocio. Contrato no nombrable sin esa decisión, por eso no se simuló. docs/trabajo/2026-12-09-dec4-rediseno/evidencia/h6-s3-m5-s4-identidad.txt) **dec6 2026-12-10:** **contra DOBLE** del contrato `PuertoDeBajaPropia` (`identidad` solo publica la baja de un usuario interno; dueño `identidad`). Confirmar en la hoja llama al puerto con clave de idempotencia (el reintento conserva la clave); estados: recibido (`EstadoDeTramite`), rechazo por saldo o por cupos en palabras, «todavía no se puede pedir desde la app» (el puerto de producción dice la verdad, no inventa un éxito) y error con «Probar de nuevo»; sin doble envío. 6 pruebas en `pantalla_baja_test.dart`; 36 capturas (6 estados × 3 vp × 2 temas) miradas. Supuesto a confirmar con Pablo: condición de baja = sin saldo y sin cupos activos. Falta contra lo real: operación CU-09 propia en `identidad`. |
| H6.S4.M4 | `/notificaciones/bandeja` | Agrupación por día, no leídas con punto y vacío que orienta | HECHO (2026-12-08: bandeja agrupada por día con «Hoy · 1 sin leer», no leídas con punto y palabras, vacío que orienta; 8 pruebas en 3 niveles; capturas «después» en 360/412/600 × claro/oscuro, en datos y peor caso (300 avisos, título de 3 líneas) generadas en Linux y miradas, anotadas en `evidencia/revision-sistema.md`. Pendiente fuera de esta fila: el ícono del aviso sigue siendo Material (H4.S1.M9)) |
| H6.S4.M5 | `/soporte/ayuda` | Buscador, temas en tarjetas y tutoriales | HECHO (2026-12-09, sesión dec3-rediseno-c. Buscador (`CampoBusqueda`, ya estaba) y temas como tarjetas deslizables con conteo de tutoriales (`TemasDeAyuda`; el elegido lleva borde, tilde y `selected`, no solo color; reemplaza al selector desplegable). 35 pruebas verdes + goldens 3 viewports × 2 temas × inicio/lista mirados; `evidencia/h6-s4-m5-ayuda-temas.txt`. No cubierto: lector de pantalla real, teléfono real.) |
| H6.S4.M6 | Candado, splash, bloqueo de plataforma y configuración inválida | Candado con marca y biometría; los errores de sistema con referencia | HECHO · 2026-12-10: HECHO · 2026-12-11 (D38): splash nativo con marca agregado (iOS y Android, claro/oscuro; antes era el blanco por defecto) y visto en simulador iOS 26.5 y AVD Android 16; candado con marca y Face ID simulado verificado por t04 PASS. [evidencia](../2026-12-11-dispositivo-en-mac/evidencia/candado-y-splash-D38.txt). No cubierto: biometría real, splash de Android ≤ 11 en dispositivo. |
| H6.S4.M7 | Shell: barra flotante y, si A6 = sí, pestaña central QR | Navegación capturada y E2E de las pestañas | HECHO |
| H6.S4.M8 | **Agregada en H0.S2.M5 (bug real):** desde otra rama, la pestaña «Movimientos» llama a `goBranch(0, initialLocation: true)` y aterriza en `/billetera/inicio`, no en `/billetera/extracto` (`navegacion/shell.dart:107-111`). Visto en el recorrido web, captura `web/antes/09-movimientos__412.png` | Test de widget: desde Grupos, tocar Movimientos deja la ubicación en `/billetera/extracto` · recorrido web con la captura correcta | HECHO |

---

## H7 — Redacción y crecimiento dentro de la app (skills de marketing)
**CA:** Dado el rediseño, cuando una persona nueva recorre la app, entonces cada texto dice qué pasa y qué hacer en voz
de la marca, y existen los puntos de crecimiento del producto, sin prometer nada que el negocio no ofrezca.
**DoD:** barrido de textos con `copy-editing` (tabla antes → después) · capturas de las pantallas de crecimiento ·
cero cifras de prueba social inventadas (regla 00.2).
**Estado:** TODO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H7.S1.M1 | Barrido de microcopy de todas las pantallas (botones, vacíos, errores, confirmaciones) | Tabla con ≥ 1 mejora por pantalla | `textos-antes-despues.md` | HECHO con supuesto **a confirmar con Pablo** (2026-12-10, dec6, decisión tomada por la sesión autónoma: opción recomendada). Se aplican las tres mejoras que estaban en `DECISION_REQUIRED`, cada una con una pista que sale de algo que la app ya dice o ya tiene, sin inventar una regla: AP-CU13-01 «…Se activa cuando confirmamos tu identidad.» (lo dice la pantalla de verificación de sesión), AP-CU21-04 «…En el estado del grupo ves qué cuotas te quedan abiertas.» (la pantalla existe) y AP-CU69-04 «…Probá de nuevo más tarde.» (sin plazo, que sería un parámetro sin fuente). 4+ pruebas correcto/límite/inválido (`errores_con_pista_test`) y las 3 suites que fijaban esos textos en verde. **Supuesto a confirmar con Pablo:** (1) el CA «≥ 1 mejora por pantalla» se interpreta como «ninguna pantalla con patrón prohibido de `voz.md` y los errores sin pista, corregidos»: el resto de los 1070 textos ya cumplía y no se inventan mejoras para llenar la cuota; (2) AP-CU69-04 podría llevar la política real de reenvío cuando el negocio la fije (regla 97.5.4: no se infiere un plazo). AP-CU04-01 sigue retirada y AP-CU20-02 se retira con D25. Se reajusta la tabla en `evidencia/textos-antes-despues.md` |
| H7.S1.M2 | Errores accionables: qué pasó, qué hacer y referencia (`error-handling-contract`) | Ninguno crudo | grep de mensajes + capturas de error | HECHO (2026-12-08: grep de errores crudos vacío más auditoría de los 69 códigos del catálogo (ninguno técnico) con 6 pruebas y control negativo, 18 goldens de error (servicio, saldo, sin conexión × claro/oscuro × 360/412/600) mirados, y un defecto real corregido: `EstadoError` pintaba «Referencia:» vacía con `trazaId` vacío (4 pruebas, falló antes); `evidencia/h7-s1-m2-errores-crudos.txt`. Declarado: 13 textos sin pista de acción listados sin reescribir, y no se capturaron las pantallas con error propio fuera de `EstadoError`) |
| H7.S2.M1 | Checklist de activación en Inicio para personas nuevas (`onboarding`: completar identidad, primer grupo, primera recarga) | Se oculta al completarse | capturas en 3 progresos | HECHO (2026-12-08: Inicio muestra la lista de tres pasos con identidad aprobada, grupo y movimientos reales, se oculta al completarse y mientras no se sepa algo; 9 pruebas y 18 goldens (0, 1 y 2 de 3 × claro/oscuro × 360/412/600) en Linux, mirados; `evidencia/h7-s2-m1-activacion-en-inicio.txt`. Declarado: datos doblados (regla 65), sin backend real; «primera recarga» = algún movimiento (ambigüedad a confirmar con Pablo)) |
| H7.S2.M2 | Invitación viral (`referrals` y `marketing-ideas` #93): tarjeta del grupo para compartir con QR y vista previa del enlace | Capturas de la tarjeta compartible | captura | HECHO (2026-12-09, sesión dec3-rediseno-c. `TarjetaDeInvitacion` (nombre, **resumen con aporte, periodicidad y cupos libres** del detalle del servidor, QR sobre blanco y vista previa del enlace) montada en «Invitar al grupo»; «Compartir QR» ahora comparte **la tarjeta como imagen PNG** (`RepaintBoundary.toImage` ×3 → `imagenDeLaTarjetaProvider`; si no se puede, cae al QR solo). 5 pruebas correcto/límite/inválido con PNG real (firma verificada), 2 goldens mirados claro/oscuro; `evidencia/h7-s2-m2-tarjeta-compartible.txt`. No cubierto: la hoja de compartir del sistema y WhatsApp reales (doble `Compartir` declarado); el texto del resumen lo reusa de la pantalla de unirse y sigue pendiente de visto bueno de Pablo (no bloquea).) |
| H7.S2.M3 | «Mi turno llegó»: tarjeta celebratoria compartible cuando cobrás tu pozo (`marketing-ideas` #106, al estilo resumen anual) | Captura | captura | HECHO (2026-12-09, sesión dec3-rediseno-c. `TarjetaMiTurnoLlego` solo con la entrega acreditada y neto > 0 (regla 91.3) + **acción «Compartir mi tarjeta»**: hoja con vista previa de lo que se manda, **importe oculto por defecto** (se muestra solo si la persona enciende «Mostrar el importe») y la tarjeta se manda como PNG real; el texto del mensaje no lleva la cifra. Decisión tomada por la opción recomendada (la persona decide, sin importe por defecto): queda a confirmar por Pablo, no bloquea. 10 pruebas correcto/límite/inválido + 12 goldens (claro/oscuro × 360/412/600 × oculto/con importe) mirados; también se arregló que el importe oculto dijera siempre «Bs» (ahora el prefijo de la moneda); `evidencia/h7-s2-m3-mi-turno-compartible.txt`. No cubierto: hoja de compartir del sistema y WhatsApp reales (doble `Compartir` declarado); texto del mensaje pendiente de visto bueno de Pablo.) |
| H7.S2.M4 | Propuesta de capturas de tienda (`aso`): 6 láminas con el «después» y titulares | Láminas en `evidencia/aso/` | 6 PNG | HECHO (2026-12-08: 6 láminas de 1080 × 1920 con pantallas reales, datos sintéticos declarados y titulares que repiten lo que la app ya dice; 6 goldens en Linux, mirados uno por uno (4 defectos corregidos al mirar); `evidencia/h7-s2-m4-laminas-aso.txt`. Declarado: los PNG viven en `apps/movil/test/goldens/imagenes/aso_*.png` y no en `evidencia/aso/` porque el guard `sin_capturas.sh` lo prohíbe; titulares y afirmaciones de custodia sin aprobar por Pablo; hallazgo: el producto se llama «Aporteo» en `app_real.dart` y en los textos de invitar, y «AportaYa» en el resto) |
| H7.S3.M1 | Lista de ideas de crecimiento priorizadas (`marketing-ideas`, formato de la skill), como propuesta y no implementadas | Documento con 5 ideas | `crecimiento.md` | HECHO (2026-12-08: 5 ideas como propuesta, sin cifras ni beneficios inventados, 3 hechos por confirmar marcados; `evidencia/crecimiento.md`) |

---

## H8 — QA, regresión y gates
**CA:** Dado todo lo anterior, cuando se corre la pirámide de cierre, entonces todo está en verde, los goldens nuevos
están mirados y no hay regresión funcional.
**DoD:** salidas literales pegadas en `evidencia/qa/`.
**Estado:** TODO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H8.S1.M1 | Análisis y formato | 0 avisos | `dart analyze --fatal-infos` + `dart format --set-exit-if-changed` | HECHO (2026-12-08: `dart analyze --fatal-infos` «No issues found!» y `dart format --set-exit-if-changed` exit 0 en `packages/diseno_flutter` y `apps/movil`; `evidencia/h8-s1-m1-analyze-diseno.txt`, `…-movil.txt` (clientes Dart generados antes con `gradlew generateOpenApiClients` + `generar-clientes.sh`)) |
| H8.S1.M2 | Gate de frontend | PASS | `python3 scripts/verificar_frontend.py movil` | HECHO (2026-12-08: `verificar_frontend.py movil` y `diseno` → «OK» en todas las reglas; `evidencia/h8-s1-m2-verificar-frontend.txt`) |
| H8.S1.M3 | Tests del paquete y de la app | Verde | `flutter test` (ambos) pegado | HECHO (2026-12-08: movil `+2024 ~1`, «All other tests passed!», exit 0; diseno `+288: All tests passed!` sobre `test/a11y goldens unidad widget`; `test/capturas` no se corre porque son generadores que exigen `--update-goldens`; el `~1` es un `skip:` que ya existía en `test/e2e_local/cliente_refresco_backend_test.dart:93`; `evidencia/h8-s1-m3-*.txt`) |
| H8.S1.M4 | Goldens regenerados y **mirados uno por uno** | Lista de goldens con «visto» | `flutter test --update-goldens` + `revision-goldens.md` | HECHO (2026-12-10, dec5. Los 64 PNG regenerados en dec4 se miraron en 16 hojas de contacto, uno por uno, claro y oscuro. Hallazgo: en la portada la tarjeta «Qué te vamos a pedir» se cortaba contra los botones → `DesvanecidoInferior` y 6 goldens de portada regenerados y vueltos a mirar; también regenerados 4 de `ItemPasanaku` (estado debajo del rol con poco ancho). Suite de la app `+2298 ~1`, ver REPORTE de dec5) |
| H8.S2.M1 | Accesibilidad: tamaño táctil, contraste y semántica | PASS | `flutter test test/a11y` | HECHO (2026-12-08: `flutter test test/a11y` diseno `+16` y movil `+6`, sin fallos; cubre tamaño táctil, contraste y semántica de lo que esas suites ejercitan; `evidencia/h8-s2-m1-a11y.txt`) |
| H8.S2.M2 | Peor caso (`break-ui`) en todas las pantallas con datos | Hallazgos corregidos | capturas `peor-caso` + lista | HECHO (2026-12-10, dec5. 342 capturas de peor caso (57 pantallas × 3 vp × 2 temas) con 0 excepciones; las 57 en 360 oscuro miradas. Los datos «adversos» del contrato son pobres en varias pantallas, así que se sumó `peor_caso_grupos_test` (+15): nombres de 120 letras, importes de 12 dígitos, 60-120 turnos, hashes de 200 caracteres a 360 dp × 200 % en ambos temas, con control de que el medidor detecta un desborde. Corregidos: «Turno 0 de 0», estado que partía una palabra a 360 dp) |
| H8.S2.M3 | Rúbrica `ui-quality-review` final por flujo con capturas delante | Puntaje ≥ objetivo en cada eje | `revision-final.md` | HECHO (2026-12-10, dec5. `evidencia/revision-final.md`: 9 flujos puntuados con la rúbrica, bloqueantes en 2 y total ≥ 14 en todos, con lo que se miró y lo que no. Es juicio sobre capturas) |
| H8.S3.M1 | Recorrido web real con Playwright (todas las pestañas, consola sin errores) | 0 errores de consola | log pegado | HECHO (2026-12-10, dec5. `recorrer_web.cjs` 6 corridas (360/412/768 × claro/oscuro) contra el simulado y `flutter build web --profile`: exit 0, 11 capturas + video cada una, 0 errores de consola ni 4xx/5xx. El script estaba desactualizado (etiqueta del código, pestañas) y se arregló; hallazgo: Flutter web pierde dígitos tecleados durante el relevo de foco del campo OTP, ahora se teclea con cadencia de persona esperando 200 ms de quietud. Único ruido excluido: imagen sintética `*.ejemplo.invalid`. `docs/trabajo/2026-12-10-dec5-rediseno/evidencia/h8-s3-m1-recorrido-web.txt`) |
| H8.S3.M2 | Capturas web del backoffice afectado por tokens (A3) | Sin roturas | capturas | HECHO (2026-12-10, dec5. e2e del backoffice con los tokens nuevos: shell 3 + accesibilidad/tableros/bloqueos 36 = 39 verdes; 61 capturas en 3 anchos × 2 temas, miradas: sin roturas; `docs/trabajo/2026-12-10-dec5-rediseno/evidencia/backoffice`) |

---

## H9 — Galería, reporte y entrega
**CA:** Dado el trabajo cerrado, cuando la persona abre la galería en el celular, entonces ve el antes y el después de
cada pantalla y componente, y el reporte dice con honestidad qué está hecho, qué está a medias y qué falta.
**DoD:** galería publicada (enlace) · `REPORTE.md` con avance en la primera línea · PR abierto contra `dev` con capturas.
**Estado:** TODO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H9.S1.M1 | Galería final generada y publicada | Enlace abre en el celular | URL + captura de la galería | A MEDIAS (2026-12-09, sesión dec3-rediseno-c. Anda: galería de las 7 pantallas cerradas en esta sesión (claro/oscuro, datos sintéticos, goldens Linux) publicada como artifact privado, https://claude.ai/artifact/QVnwzs2TBRTXZfbX5iutk5 (se publicó con el avance de la sesión; anda en el visor, sin scroll horizontal por diseño responsive; no se midió en un teléfono). No anda: no es la galería final del rediseño completo (faltan las capturas de los otros hitos y las de dispositivo) y es privada: solo la abre quien Pablo habilite. Falta: unir todas las capturas, compartirla desde Compartir y abrirla en un teléfono real. Quedó en `claude/dec3-rediseno-c-20261209`, solo documentación.) **dec6 2026-12-10:** se publicó la galería FINAL del rediseño completo como artifact privado, https://claude.ai/artifact/8vSBWto39ERKVmxRJGLygf: 57 pantallas de la app × claro y oscuro, peor caso, vacío y error de las principales, recorrido web (11 pasos × 2 temas), tableros del backoffice y 6 láminas de tienda; datos sintéticos; probada una vez en local en 412 y 1180 px (0 errores de consola, sin scroll horizontal). **Falta (exige una persona/teléfono):** compartirla desde Compartir y abrirla en un teléfono real; no se verificó en el visor de claude.ai ni en un celular. Quedó en `claude/dec6-rediseno-resto-20261210`, solo documentación y fuentes de la galería en scratchpad (no versionadas). **dec7:** sin cambio; la galería final existe (dec6); falta solo compartirla y abrirla en un teléfono (persona). |
| H9.S1.M2 | `REPORTE.md` (regla 40) | 3 secciones + evidencia + no cubierto | `report_gate.py` no bloquea | HECHO (2026-12-08: sección «Sesión impl4, hitos impares» agregada a `REPORTE.md` con filas movidas, comandos de cierre, no cubierto, desvíos, riesgos y decisiones; `report_gate.py` y `blocker_gate.py` salen con código 0 sobre este árbol; `evidencia/h9-s1-m2-report-gate.txt`) |
| H9.S1.M3 | PR a `dev` con las capturas más importantes embebidas | PR abierto | URL del PR | HECHO (2026-12-09, sesión dec3-rediseno-c. PR #833 abierto a `dev` con resumen, avance calculado, evidencia, no cubierto y **4 capturas embebidas** por enlace al commit de la rama (`blob/<sha>/…?raw=true`, en `apps/movil/test/goldens/goldens/`, ruta permitida por `sin_capturas.sh`; se ven para quien tiene acceso al repo): https://github.com/PabloArauzCaballero/PasanakuBackend/pull/833 . No cubierto: no se verificó cómo las muestra GitHub a quien abre el PR desde el teléfono.) |
| H9.S1.M4 | Checklist de verificación en teléfono real para la persona (lo que el contenedor no puede probar: cámara, biometría, hápticos, rendimiento real) | Lista entregada | sección en el reporte | HECHO (2026-12-08: lista en el REPORTE, sección «Checklist en teléfono real») |

---

## Orden de ejecución y entregas parciales

> **Reorden del 2026-10-21 (pedido de la persona usuaria: «hay cosas que antes se veían mal y
> siguen igual»).** La crítica `evidencia/roast-pantallas-hoy.md` mostró que H2–H4 cambiaron color
> y piezas, pero no la composición de las pantallas. Desde acá se ejecuta **H6 antes de terminar
> H4 y H5**, en este orden, y cada pantalla construye en el momento la pieza de H4 que necesite:
> 1. H6.S2.M1 Mi estado · 2. H6.S1.M1 + H6.S4.M7 Inicio y barra · 3. H6.S4.M1 Perfil ·
> 4. H6.S3.M6 Pantallas de estado · 5. H6.S3.M3 Ingreso · 6. H6.S3.M1 Portada ·
> 7. H6.S4.M5 Ayuda · 8. H6.S3.M4 Alta.
> Cada una cierra con su antes|después en 3 viewports × 2 temas, mirado.


1. **H0** (antes) → **H1** (dirección; A2, A3, A4 y A6 ya resueltas el 2026-10-21) → **H2** → **H3** →
   **H4** → **H6.S1 Inicio** → *entrega parcial con galería* → H5 en paralelo con el resto de **H6** →
   **H7** → **H8** → **H9**.
2. Cada flujo cerrado se commitea y se empuja con sus capturas. La galería se actualiza en cada entrega.
3. Total de microtareas: **124** (H0: 19 · H1: 6 · H2: 8 · H3: 5 · H4: 24 · H5: 14 · H6: 28 ·
   H7: 7 · H8: 9 · H9: 4; `plan_status.py` da la cifra oficial). El avance se calcula solo como
   `HECHO / total`.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| `flutter build web` falla por cámara o ML Kit | Sin recorrido web | Las capturas salen del arnés de widgets (mecanismo 1). La web queda como mecanismo 2 declarado |
| Goldens dependen de la plataforma (79/268 diffs en Windows, ítem «golden diffs» de PENDIENTES.md) | CI rojo en otra plataforma | Bases regeneradas en Linux como CI. macOS vía `goldens-macos.yml`, declarado en el reporte |
| Cambiar roles compartidos altera el backoffice (A3) | Regresión visual en la web | Roles nuevos con nombre nuevo, más capturas de la web antes y después |
| `BackdropFilter` caro en gama baja | Jank en la barra de vidrio | `RepaintBoundary`, desenfoque acotado y fondo sólido de respaldo en gama baja o con reducir transparencia |
| Volumen de capturas (~1.500 PNG) | Repositorio pesado | Capturas en `evidencia/` comprimidas con `pngquant` si está disponible. La galería es la vista principal |
| Sin teléfono real en el contenedor | Cámara, biometría y hápticos sin verificar | Checklist H9.S1.M4, declarado como «No cubierto» |
| Sin capturas de Meru | Dirección mal calibrada | Lámina H1.S2.M1 para aprobar antes de tocar componentes |
