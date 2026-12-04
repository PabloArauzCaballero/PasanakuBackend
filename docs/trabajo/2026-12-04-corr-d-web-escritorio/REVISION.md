# Revisión REV-D — PR #589 (CORR-D, web de escritorio del ciclo central)

> **VEREDICTO: FAIL — 1 Bloqueante, 3 Altas, 4 Medias, 6 Bajas.**

- Fecha: 2026-12-03 · Revisora: REV-D (no escribió este código) · Rama revisada: `claude/corr-d-web-escritorio` @ `a424c8913` contra `origin/dev` (al día).
- Rama de la revisión: `claude/rev-d-web`. Evidencia: [`evidencia-rev/`](./evidencia-rev/) (solo texto; los 42 PNG quedaron fuera del repo).
- Peldaño que alcanza el PR según esta revisión: **TESTED** en lo funcional (85 tests dirigidos en verde, reproducidos) y **no** `VERIFIED` en accesibilidad: el menú de escritorio no existe para un lector de pantalla (R-D-01).
- Sin navegador real (pedido de la orquestación): todo lo de abajo sale de tests de widget con la app real, el enrutador real y la app envuelta como en `app_real.dart`.

## Lo que sí está bien (verificado, no leído)

| Qué | Cómo | Resultado |
|---|---|---|
| Los 85 tests dirigidos del PR | `flutter test` con los 9 blancos de `evidencia/gates.txt` | `00:06 +85: All tests passed!` (`setstate-y-tests-del-pr.txt`) |
| El test del `setState` detecta la regresión | Anulé el arreglo (`if (false && fase == persistentCallbacks)`) y corrí `escritorio_marco_test.dart` | Falla con `setState() or markNeedsBuild() called during build` → el test sirve. Restaurado con `git checkout`. |
| iPad nativo (y cualquier iOS/Android) | R1: app envuelta como `app_real.dart` con `kIsWeb=false`, sin `EscritorioHabilitado`, a 1366×1024 y 1024×1366 | `barra=1 menu=0` en los dos: no hay fuga de escritorio a la app nativa |
| Web por debajo de 1024 | Captura `inicio__datos__1023__claro`: marco de teléfono y barra inferior de siempre | Igual que hoy |
| El celular no cambia | Lectura del diff: toda bifurcación es `if (esEscritorio(context))`, que es `false` en nativo y en web < 1024; en `seccion_del_grupo.dart` la lista `[...principal, ...lateral]` conserva el orden exacto de antes | Mismo árbol de widgets. **No cubierto:** goldens de Linux (Docker colgado; el job «Frontend — Flutter y Angular» del PR estaba `pending` al revisar) |
| Redimensionar en caliente cruzando 1024 | R2: `/billetera/recargar` a 1280 → 800 → 1280 | La pantalla conserva su elemento (estado) en los dos cruces; barra a 800, menú a 1280; sin excepción |
| Deep link | R6: arranque directo en `/pasanaku/grupos/g1` a 1280 | Menú presente y «Mis grupos» encendida |
| Tabla de movimientos | Capturas `inicio__*__1280/1440` | Moneda en cada importe (`−Bs 4,44`), importe alineado a la derecha con cifras tabulares, sentido con palabra e ícono |
| Estados en escritorio | Capturas `inicio__{vacio,error}`, `grupo__error`, `mis-grupos__vacio` | Existen y orientan (vacío con acción, error con «Volver a intentar» y código de seguimiento) |
| Sin librerías nuevas | `git diff origin/dev --stat -- '*pubspec*' '*package.json'` | vacío |
| Contraste del menú | Medido sobre `tokens.json` | `text3/surface` 5,32 claro · 5,54 oscuro; `brandTexto/brandBg` 7,11 · 4,72; anillo de foco `brand/surface` 8,16 · 7,67 |

## Hallazgos

### R-D-01 — Bloqueante — El menú lateral no existe para el lector de pantalla
- **Reproducción:** `evidencia-rev/rev_d_tmp_test.dart.txt`, test R4: con `ensureSemantics()` a 1280 se recorre el árbol semántico entero. A 1280 aparecen «Tu billetera», «Ayuda», «Avisos…» y el contenido, pero **ningún** nodo de «Menú principal», del logo ni de una sola entrada. A 412 (R4b) la barra inferior sí está («Inicio», «Grupos», «Escanear invitación», «Movimientos», «Perfil»). Salidas en `widget-rev.txt`.
- **Causa demostrada:** la ruta de la rama pinta un `ModalBarrier` (con `BlockSemantics`) **después** del menú dentro de la misma frontera semántica del `Row`; `BlockSemantics` descarta lo pintado antes. En el celular la barra se pinta después del cuerpo y no le pasa.
- **Arreglo verificado:** envolver el hijo del `Expanded` del contenido en `Semantics(container: true, …)`. Lo apliqué temporalmente y R4 lista las 13 entradas con `tap=true`, `boton=true` y `sel` correcto (revertido después).
- **Dónde:** `apps/movil/lib/navegacion/escritorio/shell_de_escritorio.dart:37`. Falta además un test que recorra la semántica **dentro del shell** (`menu_lateral_test.dart` prueba el menú suelto y por eso no lo vio).

### R-D-02 — Alta — El logo se anuncia como botón pero no se puede activar con el lector
- **Reproducción:** R4 con el arreglo de R-D-01 aplicado: `"AportaYa, volver a la billetera" tap=false boton=true`.
- **Causa:** `Semantics(button: true, label: …)` sobre `ExcludeSemantics(child: InkWell(…))`: el `ExcludeSemantics` se lleva la acción `tap` del `InkWell` y el `Semantics` de afuera no tiene `onTap`.
- **Dónde:** `apps/movil/lib/navegacion/escritorio/menu_lateral.dart:94-99`. Arreglo: `Semantics(button: true, label: …, onTap: alTocar, …)` o sacar el `ExcludeSemantics` y poner `excludeSemantics: true` + `onTap`.

### R-D-03 — Alta — No hay `REPORTE.md` aunque el plan dice 12/12 HECHO
- **Reproducción:** `git ls-tree -r --name-only a424c8913 docs/trabajo/2026-12-04-corr-d-web-escritorio` lista `PLAN.md` y `evidencia/*`, sin `REPORTE.md`. El commit `a424c8913` se titula «reporte, avance 12/12» pero solo toca `PLAN.md` y `evidencia/pr.json`.
- **Regla:** 40 §1 y §6, y 00 §5.2. **Dónde:** `docs/trabajo/2026-12-04-corr-d-web-escritorio/`.

### R-D-04 — Alta — El orden de Tab arranca en el contenido y deja el menú para después
- **Reproducción:** R5 a 1280 en `/billetera/inicio`: las tres primeras pulsaciones de Tab van a `Rect(1152,8,1200,56)` (Ayuda), `Rect(1200,8,1248,56)` (Avisos) y `Rect(615,467,928,515)` (botón del contenido); recién en la cuarta llega al logo y después a las entradas. Enter sobre «Mis grupos» navega bien.
- **Por qué es Alta:** WCAG 2.4.3 (orden del foco). La navegación principal, a la izquierda y primera en la lectura, queda detrás de todo el contenido, y el docstring afirma lo contrario («recorre sus entradas con Tab en orden»). Con una pantalla de muchos campos (cobrar, perfil) hay que recorrer el formulario entero para llegar al menú.
- **Dónde:** `apps/movil/lib/navegacion/escritorio/menu_lateral.dart:14` y `:46` (`FocusTraversalGroup` sin orden respecto del contenido) y `shell_de_escritorio.dart:31-52`. Arreglo: `FocusTraversalGroup(policy: OrderedTraversalPolicy())` en el `Row` con `FocusTraversalOrder` 1 para el menú y 2 para el contenido, y un test de orden.

### R-D-05 — Media — Cada `push` o `pop` dentro de una rama hace saltar el ancho de la pantalla de abajo
- **Reproducción:** R3 a 1280: el inicio mide 984; al apilar `/billetera/recargar`, **durante la transición** el inicio pasa a 720; al volver, recargar pasa de 720 a 984 mientras sale. Es el salto que la ejecutora reconoce en el plan («aceptado y declarado»).
- **Por qué es Media y no Baja:** ocurre en el camino principal: Aportar, Recargar, Retirar y «Ver extracto» desde el inicio, y cobrar desde un grupo. La página de abajo se reacomoda a la vista en cada navegación.
- **Dónde:** `shell_de_escritorio.dart:44` y `:59` (`anchoParaRuta(ubicacion)` se aplica al navegador entero según la ruta de arriba). Arreglo: que cada página lleve su propio ancho máximo, no el shell.

### R-D-06 — Media — La campana, y cualquier ruta de arriba, devuelven toda la web al marco de teléfono
- **Reproducción:** R8 y la captura `bandeja__datos__1280__claro`: a 1280, `push('/notificaciones/bandeja')` desde cualquier pantalla del ciclo central quita el menú (`menu=0`) y muestra un teléfono de 430 en el centro de la ventana. Lo mismo pasa con `alianzas`, `identidad requerida` e invitación (`shell_a_la_vista.dart:12-15`). `escritorio_marco_test.dart` lo fija como esperado.
- **Por qué importa:** la campana está en la cabecera de cada pantalla principal. Es justo el «es el celular metido en la web» que Pablo pidió sacar, ahora alternando con el escritorio.
- **Dónde:** `apps/movil/lib/app_real.dart:50`, `navegacion/escritorio/shell_a_la_vista.dart:12`. Mínimo: la bandeja en la columna de lectura, o declararlo como ambigüedad AD5 para que Pablo decida antes de mergear.

### R-D-07 — Media — Quedan patrones del celular estirados en escritorio
- **Reproducción, capturas:**
  - `aportar__datos__1280__claro`: «Pagar mi cuota» queda pegado al borde inferior de la ventana (y≈733) con unos 600 px vacíos encima. Es la barra de acción del celular. El título queda a y≈19, sin aire ni «volver».
  - `grupo__datos__1440__oscuro`: cinco botones píldora de ancho completo apilados en la columna izquierda (firmar, orden, invitar, solicitudes, cobrar).
  - `mis-grupos__datos__1440__claro`: «Organizar» y «Unirse» como píldoras de 590 px apiladas.
- **Dónde:** `pantallas/pasanaku/seccion_del_grupo.dart:58-125` (lista `principal`), `pantallas/pasanaku/pantalla_mis_grupos.dart:57-61` y la pantalla de aporte (fuera del diff: es la composición que hereda). En la rúbrica, dimensión 1 (jerarquía) = 1.

### R-D-08 — Media — Conflicto con #588 y tope de líneas roto al mergear
- **Reproducción:** `evidencia-rev/conflictos.txt`.
  1. **Conflicto de contenido** en `pantallas/pasanaku/seccion_del_grupo.dart`: #588 agrega `AccesoAlTraspaso(detalle: d)` entre el orden de cobro y los integrantes, y #589 partió esa lista en `principal` y `lateral`. Hay que decidir la columna; propongo `principal`, porque es una acción.
  2. `navegacion/shell.dart` se mergea solo y queda en **208 líneas**, por encima del gate de 200. #589 lo dejó en 199 sin margen.
  3. La entrada **Tienda** que #588 agrega a la barra no está en `navegacion/escritorio/destinos_de_escritorio.dart:19-67`: tras los dos merges, a ≥1024 la tienda no tiene entrada y `destinoActivo('/alianzas/tienda')` da `null`, así que ninguna entrada se enciende. Además `/alianzas/tienda` cae en `anchoParaRuta` como lectura (720), y si la rama no es del shell, al marco (ver R-D-06).
- **#591** (CORR-A, recarga y cuenta de cobro; no es «billetera» como dice el pedido): sin conflicto textual (`merge-tree` limpio). Toca `pantalla_perfil.dart`, que en escritorio queda en la columna de 720 sin cambios.

### R-D-09 — Baja — Al cruzar 1024 se recrean el vigilante y el aviso de verificación
- **Reproducción:** R2: `vigilante mismo=false` (las pantallas sí conservan su elemento). `VigilanteDeAprobacion`, `AvisoDeVerificacion` y `_RamaConTransicion` cambian de lugar en el árbol (`navegacion/shell.dart:74-92`) y pierden su estado; el vigilante vuelve a arrancar su consulta. Arreglo: `GlobalKey` en `cuerpo` o mantenerlo a la misma profundidad.

### R-D-10 — Baja — Literales y duplicados (regla 95.1.5)
- `pantallas/escritorio/grilla_de_tarjetas.dart:12` `anchoMinimo = 380` suelto. `packages/diseno_flutter/lib/moviles/como_en_un_telefono.dart:29` `anchoSinMarco = 1024` duplica `anchoDeEscritorio`. `navegacion/escritorio/menu_lateral.dart:107` `Espacio.s7 * 2.5` usa un token de espacio como ancho de logo. Los cortes de `corte.dart` tienen nombre y motivo: aceptables.

### R-D-11 — Baja — El estado activo del menú se distingue poco
- `brandBg` sobre `surface` mide 1,13:1 y el hover (`surface2`) 1,09:1. Cumple 1.4.1 porque la entrada activa va en negrita y anunciada como seleccionada, pero a la vista apenas se nota. Sugiero una barra o indicador de 3:1 (`entrada_del_menu.dart:38-40`).

### R-D-12 — Baja — La tabla no tiene estructura de tabla para el lector
- `pantallas/escritorio/tabla_de_movimientos.dart:38-64`: un `Table` de Flutter sin rol de tabla. Solo los encabezados llevan `header: true`, así que el lector lee celda por celda sin relación fila-columna (1.3.1). Mínimo: una etiqueta por fila que junte fecha, concepto, sentido e importe.

### R-D-13 — Baja (preexistente, ahora expuesto) — Desborde con texto al 200 %
- R7 a 1024×600 con escala 2,0: `RenderFlex overflowed by 120 pixels` en `pantallas/billetera/pantalla_de_saldo.dart:37` (Column, estado de error). No viene del diff, pero antes ese ancho quedaba dentro del marco.

### R-D-14 — Baja — Pantallas interiores sin «volver» en escritorio
- `aportar` y `extracto`, abiertas por el menú o por deep link (`canPop=false`, R6), solo salen por el menú. La ejecutora lo reconoce; queda anotado.

## Rúbrica `ui-quality-review` (capturas propias, 1280 y 1440 × claro y oscuro)

| # | Dimensión | Puntaje | Nota |
|---|---|---|---|
| 1 | Jerarquía | 1 | Inicio bien (cifra y tabla). Grupo y mis grupos: pilas de píldoras del celular (R-D-07) |
| 2 | Alineación y grilla | 2 | Columnas 5/6 y 6/5 coherentes |
| 3 | Espaciado | 1 | Aportar con un vacío de unos 600 px y el botón al pie (R-D-07); títulos interiores pegados arriba |
| 4 | Consistencia con el sistema | 2 | Tokens y piezas existentes; literales menores (R-D-10) |
| 5 | Contraste / accesibilidad | **0** | Menú invisible para el lector (R-D-01), logo sin acción (R-D-02), orden de Tab (R-D-04) |
| 6 | Densidad | 1 | Con los datos del contrato sobra vacío |
| 7 | Estados | 2 | Vacío y error existen en escritorio. Carga: no capturada (el adaptador por contrato responde al instante) |
| 8 | Pulido | 1 | Hover y activo apenas visibles (R-D-11) |

**Puntaje 10/16: bloqueantes 1, 4, 5, 7 = 1/2/0/2 → RECHAZADA.** ¿Sigue pareciendo una copia del celular estirada? El inicio no. El detalle del grupo, mis grupos y aportar todavía sí, y la campana vuelve a meter la web en el teléfono.

## Qué corregir para pasar
1. R-D-01: `Semantics(container: true)` alrededor del contenido del shell, más un test semántico **en el shell**.
2. R-D-02: `onTap` en la semántica del logo.
3. R-D-03: escribir `REPORTE.md` (regla 40).
4. R-D-04: orden de foco menú → contenido, con test.
5. R-D-05: ancho máximo por página, no por shell.
6. R-D-06: bandeja (y alianzas) sin marco en escritorio, o decisión de Pablo registrada.
7. R-D-07: acciones del grupo y de mis grupos en fila o con ancho de acción; aporte sin la barra pegada al pie.
8. R-D-08: coordinar con #588: columna de `AccesoAlTraspaso`, entrada «Tienda» en `destinos_de_escritorio.dart` y bajar `shell.dart` del tope (sacar `_destinos` o el bloque de escritorio a otro archivo).

## No cubierto
- Navegador real (Chrome/Safari): rueda, hover real, zoom del navegador, `Escape` (el código nuevo no tiene diálogos que cerrar) y redimensionar arrastrando la ventana.
- Goldens del celular en Linux (Docker colgado, no lo reinicié) y el job de CI «Frontend — Flutter y Angular», que estaba `pending`.
- Estado «cargando» en escritorio y el peor caso de la tabla (el ejemplo `adverso` del contrato de movimientos trae una sola fila corta).
- Lector de pantalla real (VoiceOver o NVDA sobre la web): lo de R-D-01 y R-D-02 sale del árbol semántico de Flutter, que es lo que la web expone.

## Desvíos de la revisión
- **Candado de Flutter:** `/tmp/pasanaku-flutter.lock` lo tenía otra sesión (CORR-C, `corrc_v3.sh`, PID 629 → `flutter test` PID 1059), colgada en `hooks_runner/objective_c` con 0 % de CPU y 2,65 s de CPU en más de 34 minutos. Esperé unos 35 minutos con otras tres sesiones en cola. No maté el proceso ajeno: corrí mis comandos **sin el candado**, de a uno y con ese proceso ocioso. Ese proceso sigue colgado: lo tiene que bajar quien lo lanzó, o Pablo.
- Los clientes Dart generados (`clientes/dart/*/lib/src`, no versionados) los copié del worktree de CORR-C. Antes comprobé con `cmp` que los 14 contratos OpenAPI son idénticos byte a byte (0 diferencias). `tokens.dart` lo generé con `packages/tokens/scripts/a-dart.mjs`.
- Los dos archivos de test de la revisión eran temporales: los borré del árbol y quedan como `.txt` en `evidencia-rev/` para poder reproducir.

## Decisiones y ambigüedades
- La severidad de R-D-06 depende de AD2/OUT del plan (las notificaciones quedaron fuera del ciclo central). La puse en Media porque la campana está **dentro** del ciclo central. Confirmar con Pablo.
- Pablo tiene que confirmar AD1 (que «Billetera» sea en la práctica el «Inicio» con otro nombre) y AD3 (el iPad fuera).

---

# Pasada 2 — sobre `7e1407b1a` (y `219e420da`, REPORTE.md)

> **VEREDICTO PASADA 2: FAIL — 0 Bloqueantes, 1 Alta (nueva, regresión), 0 Medias, 5 Bajas.**

- Fecha: 2026-12-03 · Rama revisada: `origin/claude/corr-d-web-escritorio` @ `7e1407b1a`, mergeada en `claude/rev-d-web` para probar.
- Todo Flutter corrió bajo `flock.py /tmp/pasanaku-flutter.lock`: esta vez el candado no estaba trabado.
- Evidencia: [`evidencia-rev/pasada2.txt`](./evidencia-rev/pasada2.txt). Tests de la revisora en `pasada2_*.dart.txt`; se borraron del árbol después de correrlos.
- Ciclo de la revisión: test de widget con la app real, `comoEnLaWeb` (igual que `app_real.dart`) y el enrutador real. Sin navegador.

## Estado de cada hallazgo de la pasada 1

| ID | Estado | Reproducción |
|---|---|---|
| R-D-01 | **Cerrado** | P1 a 1280 sobre la app completa: «Menú principal», el logo y las 9 entradas están en el árbol semántico, cada una con `[tap]` |
| R-D-02 | **Cerrado** | P1: «AportaYa, volver a la billetera[tap]» |
| R-D-03 | **Cerrado** | Existe `REPORTE.md` (`219e420da`) |
| R-D-04 | **Cerrado** | P2: Tab desde cero → logo, Billetera, …, Ayuda, y recién después el contenido (Ayuda y Avisos de la cabecera, el botón); el ciclo vuelve al logo |
| R-D-05 | **Cerrado** | P3: el inicio sigue en 984 durante el push y recargar sigue en 720 durante el pop; ya no hay salto |
| R-D-06 | **Cerrado** | P5 y P7: la bandeja (por push y por deep link) se ve con el menú y en columna de 720; captura `bandeja__datos__1280__claro` |
| R-D-07 | **Cerrado** | Capturas: en el grupo las acciones van en fila (`grupo__datos__1440__oscuro`); en Aportar el botón va bajo el contenido (`aportar__datos__1280__claro`); en mis grupos, «Organizar» y «Unirse» van lado a lado |
| R-D-08 | **Abierto como coordinación (Baja)** | Con #588 sigue el conflicto de contenido en `seccion_del_grupo.dart`. `shell.dart` tras el merge queda en 142 líneas (antes 208). La entrada «Tienda» no puede ir antes de que exista la ruta: queda el punto de extensión documentado en `destinos_de_escritorio.dart`, y quien mergee #588 tiene que agregarla. #591 sigue sin conflicto |
| R-D-09 | **Cerrado** | P9: al cruzar 1280 → 800 → 1280 se conservan la pantalla y el vigilante (`vigilante mismo=true`) |
| R-D-10 | **Cerrado** | `anchoMinimoDeTarjeta` y `_anchoDeLaPalabra` con nombre y motivo |
| R-D-11 | **Cerrado** | Barra de marca a la izquierda de la entrada activa (visible en todas las capturas) |
| R-D-12 | **Cerrado** | `tabla_de_movimientos.dart:91-93`: una etiqueta hablada por fila |
| R-D-13 | **Cerrado** | P10 a 1024×600 con texto al 200 %: `errores=[]` |
| R-D-14 | Abierto (Baja) | Las pantallas interiores abiertas por menú o deep link siguen sin «volver» (sin cambio) |

## Hallazgos nuevos

### R-D-15 — Alta — Con un diálogo u hoja modal abiertos, el menú sigue vivo debajo (regresión de `EscritorioDeLaApp`)
- **Reproducción:** P4 a 1280 en el inicio: `showDialog` y `showModalBottomSheet` sobre el navegador de la app. En los dos casos:
  1. el menú sigue en el árbol semántico («Mis grupos[tap]»);
  2. el primer Tab con el modal abierto **sale del modal** y va al logo, y después recorre el menú;
  3. un clic en «Mis grupos» navega **debajo** del modal (`ruta=/pasanaku/mi-estado`) y el modal queda abierto encima de otra pantalla (`modal-sigue=true`).
- **Por qué es Alta:** en el ciclo central hay hojas modales reales: `HojaDeConfirmacion` en `inicio_del_grupo.dart` y la hoja de `CampoDeSeleccion` en el formulario de cobro. Con el menú vivo, la persona puede dejar una confirmación abierta sobre una pantalla que no es la suya. Además el modal no atrapa el foco ni oculta el resto al lector (WCAG 2.4.3 y 1.3.1 para modales). En el celular la barrera tapaba la barra inferior; esto lo trajo mover el menú por encima del navegador.
- **Dónde:** `apps/movil/lib/navegacion/escritorio/escritorio_de_la_app.dart:113-150`. El menú queda fuera del `Navigator` y la barrera de las rutas emergentes no lo cubre.
- **Arreglo sugerido:** que el menú se apague mientras haya una ruta emergente arriba. Por ejemplo, un `NavigatorObserver` que detecte `PopupRoute` y envuelva el menú en `ExcludeFocus` + `IgnorePointer` + `ExcludeSemantics`, o pinte una barrera equivalente sobre el menú. Agregar un test con un diálogo abierto que pruebe Tab, el clic y la semántica.

### R-D-16 — Baja — En la bandeja ninguna entrada del menú queda encendida
- P5 y P7: `activas=[]` en `/notificaciones/bandeja`. Es coherente (la bandeja no está en el menú), pero la persona pierde la referencia de dónde está. Sugerencia: dejar encendida la entrada de origen, o ninguna pero con el título de la página como ancla, que ya lo es.

### R-D-17 — Baja, preexistente — `/` con sesión muestra «Ruta no encontrada» en el marco de teléfono
- P7: `/` y `/ruta-que-no-existe` con sesión dan `menu=0` y el `errorBuilder` dentro del marco. No viene de este PR (el `errorBuilder` no cambió), pero en escritorio la raíz debería redirigir a `/billetera/inicio`.

### R-D-18 — Baja — Mis grupos: «Revisar mi verificación» queda colgado bajo la segunda columna
- Captura `mis-grupos__datos__1440__claro`: la tercera acción no se alinea con la grilla de dos de arriba (`pantallas/escritorio/acciones_en_fila.dart`).

## Regresiones buscadas sin hallazgo

| Qué | Resultado |
|---|---|
| Sin sesión, a 1280, en `/billetera/inicio`, `/`, `/portada`, `/notificaciones/bandeja` y `/alianzas/tienda` | Redirige a `/ingreso?volver=…` o queda en la portada, con `menu=0` y sin excepción (P6) |
| Deep link con sesión a `/pasanaku/grupos/g1` y a la bandeja | Aparece el menú, con «Mis grupos» encendida en el grupo (P7) |
| iPad nativo apaisado y vertical, celular web 412, web 1023 | `barra=1 menu=0` en los cuatro (P8) |
| Los 13 blancos dirigidos de `gates-rev-d.txt` | `01:03 +120: All tests passed!` |
| `dart analyze --fatal-infos lib test` y `verificar_frontend.py movil` | `No issues found!` y `TODO OK` (`shell.dart` en 133 líneas) |
| Capturas a 1280 y 1440, claro y oscuro, más vacío, error y peor caso | 42 generadas y miradas: `inicio` (claro y oscuro), `grupo`, `mis-grupos`, `aportar`, `bandeja` |

Rúbrica `ui-quality-review` de la pasada 2: jerarquía 2 · grilla 2 · espaciado 2 · sistema 2 · **accesibilidad 1** (R-D-15) · densidad 1 · estados 2 · pulido 2 = **14/16. La dimensión 5, que es bloqueante de la rúbrica, no llega a 2, así que la pantalla queda RECHAZADA** hasta cerrar R-D-15.

## Qué falta para PASS
1. R-D-15: apagar el menú (foco, puntero y semántica) mientras haya una ruta emergente, con su test.
2. Las Bajas (R-D-08 como coordinación con #588, R-D-14, R-D-16, R-D-17, R-D-18) no bloquean el PASS; quedan anotadas.

## No cubierto en la pasada 2
- Navegador real, lector de pantalla real y goldens del celular en Linux (Docker sigue sin tocarse).
- La hoja real de `CampoDeSeleccion` y `HojaDeConfirmacion` dentro de su pantalla: P4 usa `showDialog` y `showModalBottomSheet` genéricos sobre el mismo navegador, que es el mecanismo que esas piezas usan.

---

# Pasada 3 — sobre `e4d2271fe` (observador de emergentes)

> **VEREDICTO PASADA 3: FAIL — 0 Bloqueantes, 1 Alta (R-D-19, nueva), 0 Medias.** R-D-15 y R-D-16 quedan cerrados.

- Fecha: 2026-12-03 · `e4d2271fe` mergeado en `claude/rev-d-web` (commit normal, sin force push). Todo corrió bajo `flock.py`.
- Evidencia: [`evidencia-rev/pasada3.txt`](./evidencia-rev/pasada3.txt). Tests de la revisora en `pasada3_rev_d3_tmp_test.dart.txt`; se borraron del árbol después de correrlos.

## R-D-15, con las hojas reales: cerrado

| Caso | Resultado |
|---|---|
| `CampoDeSeleccion` real del formulario de cobro (`/pasanaku/grupos/:id/cobrar`, datos del contrato), con la hoja abierta | `hayAbierta=true`, el menú fuera del árbol semántico, Tab no entra al menú y el clic en «Perfil» no navega (Q1) |
| Escape sobre esa hoja | Se cierra; `hayAbierta=false` y el menú vuelve a la semántica (Q1) |
| `HojaDeConfirmacion.mostrar` real desde la billetera | El menú queda tapado: sin semántica, sin Tab y sin clic (Q2) |
| Hoja con un diálogo apilado encima, cerrados con Escape uno por uno | Tras el primer Escape se cierra el diálogo y sigue tapado, porque la hoja sigue abierta. Tras el segundo se cierra la hoja y el menú vuelve (Q2) |
| Diálogo reemplazado por otro (`pushReplacement`) y después cerrado | Tapado mientras está el segundo; libre al cerrarlo (Q4) |
| Diálogo y hoja genéricos (P4 de la pasada 2) | Sin menú en la semántica, Tab queda dentro del modal y el clic en el menú no navega |
| R-D-16 | P5: la bandeja apilada sobre la billetera enciende «Billetera». Por deep link no hay pantalla de abajo y no se enciende ninguna, que es lo esperable |

## R-D-19 — Alta — Si la ruta cambia con una hoja abierta, el menú queda muerto para el resto de la sesión
- **Reproducción (Q3 y Q3b):** con `HojaDeConfirmacion` abierta en la rama de la billetera, hago `go()` a otra ruta (`/pasanaku/mi-estado`, `/notificaciones/bandeja` o `/portada`). En la web eso pasa al escribir la URL, con adelante y atrás del navegador, o con un redirect por sesión vencida.
  1. **Cambio de rama:** la hoja queda en la rama de atrás, fuera de la vista (`hojaVisible=0`), pero `hayAbierta=true`. El menú de la rama nueva está apagado sin ningún modal a la vista.
  2. **Salir del shell y volver** (bandeja o portada, y después `/billetera/inicio`): el navegador de la rama se descarta sin `didPop` ni `didRemove` y la ruta vieja **queda para siempre** en `_abiertas`. Ya en `/identidad/perfil`, sin ninguna hoja en pantalla (`hojasEnPantalla=0`), el clic en «Movimientos» **no navega** (`→ /identidad/perfil`). El menú no vuelve hasta recargar la página.
- **Dónde:** `apps/movil/lib/navegacion/escritorio/emergentes.dart:10-28`. `hayAbierta` mira un `Set` que solo se vacía con `didPop`, `didRemove` o `didReplace`. No ve si la ruta sigue activa ni si su navegador está a la vista.
- **Arreglo sugerido:** que `hayAbierta` cuente solo las rutas vivas y visibles, por ejemplo `r.isActive && r.navigator?.mounted == true && TickerMode.valuesOf(r.navigator!.context).enabled`. Además, limpiar el `Set` cuando el enrutador cambia de ubicación. Agregar un test de cambio de rama y otro de salir y volver al shell con una hoja abierta.

## Regresiones: ninguna
- iPad nativo apaisado y vertical, web a 412 y web a 1023: `barra=1 menu=0` (P8).
- Sin sesión, todo va a ingreso o portada sin menú (P6). Deep links al grupo y a la bandeja con menú (P7).
- P1, P2, P3 y P9 siguen como en la pasada 2.
- Los tests del PR (`escritorio_modal`, `escritorio_marco`, `menu_lateral`, `shell_por_ancho`, `escritorio_pantallas`, `pestanas`, `deep_link`, `enchufe_de_rutas`, `detalle_ux_del_grupo` y `billetera`) más los míos: `00:11 +112: All tests passed!`.

## No cubierto en la pasada 3
- Tocar afuera de la hoja de `CampoDeSeleccion`: mi toque en (700, 30) no la cerró (`hojaVisible=2` y `hayAbierta=true`, coherentes entre sí). No sé si esa hoja ocupa casi todo el alto o si no se cierra al tocar afuera. Hay que mirarlo en un navegador real.
- Navegador real, lector de pantalla real y goldens de Linux.

## Qué falta para PASS
R-D-19 con sus dos tests. Las Bajas de la pasada 2 (R-D-08 como coordinación con #588, R-D-14, R-D-17 y R-D-18) siguen anotadas y no bloquean.

---

# Pasada 4 — sobre `396c52150` (filtro por `isActive` y `TickerMode`)

> **VEREDICTO PASADA 4: PASS — 0 Bloqueantes, 0 Altas, 0 Medias.** R-D-19 queda cerrado. Hay una Baja nueva (R-D-20) que la UI de hoy no puede alcanzar, y siguen anotadas las Bajas anteriores (R-D-08 como coordinación con #588, R-D-14, R-D-17 y R-D-18). El peldaño es `TESTED` con tests de widget. No hubo navegador ni lector de pantalla reales.

- Fecha: 2026-12-03 · `396c52150` mergeado en `claude/rev-d-web` con commit normal, sin force push. Todo bajo `flock.py`.
- Evidencia: [`evidencia-rev/pasada4.txt`](./evidencia-rev/pasada4.txt). Test de la revisora en `pasada4_rev_d4_tmp_test.dart.txt`; se borró del árbol después de correrlo.

## R-D-19: los tres casos, reproducidos por mí con el mismo test de la pasada 3 (Q3 y Q3b)

| Con una `HojaDeConfirmacion` abierta en la billetera, `go()` a… | Pasada 3 | Pasada 4 |
|---|---|---|
| otra rama (`/pasanaku/mi-estado`) | `hayAbierta=true` con la hoja fuera de la vista, y el menú muerto | `hayAbierta=false` y el menú navega. Al volver a la billetera la hoja reaparece y el menú se tapa de nuevo: `hayAbierta=true`, `hojaVisible=1`, coherente |
| la bandeja, y vuelta al shell | El menú queda muerto para siempre | `hayAbierta=false`; en el perfil el clic en «Movimientos» navega a `/billetera/extracto` |
| la portada, y vuelta | El menú queda muerto | En la portada: con marco, sin menú. Ya en el perfil: `hayAbierta=false` y el menú navega |

## Casos que el filtro tenía que cubrir

| Caso | Resultado |
|---|---|
| Q5 · Diálogo en el **navegador de arriba** (`useRootNavigator: true`) sobre una rama, y después `go()` a otra rama | El diálogo sigue a la vista sobre la rama nueva, y el menú sigue tapado y no navega: **coherente** |
| Q6 · La **sesión vence** (`cerrar(motivo: caducada)`) con una hoja abierta | Redirige a `/ingreso?volver=…`, sin menú, la hoja desaparece y `hayAbierta=false`, sin excepción |
| Q7 · **La bandeja sobre una hoja** (`push`) y después volver | En la bandeja la hoja queda tapada y `hayAbierta=false`. Al volver, la hoja aparece otra vez y el menú se tapa: **coherente** |
| Q1, Q2 y Q4 (hojas reales, apiladas y reemplazadas) | Igual que en la pasada 3: correctos |

### R-D-20 — Baja — Con la bandeja apilada sobre una hoja, Tab no mueve el foco
- **Reproducción (Q8):** en la billetera, con `HojaDeConfirmacion` abierta, hago `push('/notificaciones/bandeja')` y aprieto Tab 10 veces. El foco se queda en un `FocusScopeNode` del área de contenido y no llega al menú ni a la bandeja. Sin la hoja debajo, el mismo recorrido entra al menú.
- **Por qué es Baja:** hoy la UI no puede llegar a ese estado. El único `push` a la bandeja es la campana (`accion_de_avisos.dart:25`), que queda bajo la barrera de la hoja, y los deep links usan `go`, que este caso ya cubre. Es latente: queda anotado para el día que algo apile una ruta de arriba por código con una hoja abierta. El mismo atrapamiento de foco ocurriría en el celular, porque es cómo Flutter maneja el foco de la ruta modal tapada.
- **Dónde:** `navegacion/escritorio/escritorio_de_la_app.dart`, en `_alTeclear`, que solo rescata el foco cuando no hay emergentes.

## Regresiones: ninguna
- iPad nativo apaisado y vertical, web a 412 y web a 1023: `barra=1 menu=0` (P8).
- Sin sesión, todo va a ingreso o portada sin menú (P6). Deep links al grupo y a la bandeja con menú (P7).
- P3, P4, P5 y P9 sin cambios.
- `00:18 +115: All tests passed!` (los tests del PR, `deep_link`, `pestanas`, `enchufe_de_rutas`, `billetera`, `detalle_ux_del_grupo` y los míos). `dart analyze --fatal-infos lib`: `No issues found!`. `verificar_frontend.py movil`: `TODO OK`.

## No cubierto (se arrastra)
- Navegador real (hover, rueda, zoom, atrás y adelante de verdad), lector de pantalla real, goldens del celular en Linux y el job de CI del PR.
- Tocar afuera de la hoja de `CampoDeSeleccion`: en el test no la cerró (Q1); hay que mirarlo en el navegador.
