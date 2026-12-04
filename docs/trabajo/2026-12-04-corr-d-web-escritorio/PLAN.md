# Plan — CORR-D: la web del participante adaptada a escritorio (H7 del plan maestro)

- Fecha: 2026-12-04 · Repos afectados: PasanakuBackend (monorepo), solo `apps/movil` y `packages/diseno_flutter` · Predecesor: plan maestro `docs/trabajo/2026-12-04-correcciones-pre-build/PLAN.md` (rama `claude/correcciones-pre-build`), H7, decisión D2.
- Rama: `claude/corr-d-web-escritorio` desde `origin/dev`.
- Resultado observable: en `https://app.aportaya.161.97.85.216.sslip.io` (Flutter web de `apps/movil`, `despliegue/TEST.md:9`), con una ventana de ≥ 1024 px, el ciclo central (billetera/inicio, movimientos, grupos, detalle del grupo, aporte, cobro, perfil) se ve con menú lateral fijo, contenido con ancho máximo y columnas donde aportan — no la app del celular metida en un marco de teléfono. En el celular (y en la web por debajo de 1024 px) todo queda exactamente igual.
- Kill-test: test de widget a 1280 px que no encuentra `MenuLateral` o sí encuentra `BarraPestanas`; o uno a 360/412 px que encuentra `MenuLateral`.

## Alcance
- IN: shell de escritorio (menú lateral fijo, contenedor con ancho máximo, composición por ruta); liberar el marco «como en un teléfono» solo en las rutas del shell y desde 1024 px; inicio en dos columnas; movimientos en tabla; grupos en grilla; detalle del grupo con orden de cobro e integrantes al costado; aporte, cobro y perfil en columna de lectura centrada; foco visible, teclado y contraste AA en lo nuevo.
- OUT: pantallas fuera del ciclo central (alta, portada, ingreso, invitación, alianzas, notificaciones, traspaso, transparencia, etc.: siguen en el marco de teléfono, van en el build siguiente); archivos internos de cobro y recarga (CORR-A); `pantallas/identidad/**` (CORR-B); traspaso y tienda de aliados (CORR-C); el sitio público `apps/web`; el PLAN maestro.
- Ambigüedades registradas:
  - AD1 — «sin entrada Inicio separada» viene de la preferencia del backoffice. Supuesto: el logo vuelve a `/billetera/inicio` y esa misma pantalla figura en el menú como «Billetera» (es la billetera con el resumen). Confirmar con Pablo.
  - AD2 — Entre 600 y 1023 px (tablet) la web sigue mostrando el marco de teléfono de hoy. Supuesto: «el celular queda igual» incluye ese tramo; la composición de tablet va en el build siguiente. Confirmar con Pablo.
  - AD3 — La composición de escritorio se activa solo en web (`kIsWeb`). La app de iOS declara iPad (`TARGETED_DEVICE_FAMILY = 1,2`); activarla ahí cambiaría TestFlight sin revisión visual en iPad. Confirmar con Pablo si quiere el iPad apaisado también.
  - AD4 — La entrada de la tienda de aliados que agrega CORR-C a la barra no aparece sola en el menú lateral: hay que sumarla en `destinos_de_escritorio.dart`. Se avisa en el PR.

## H1 — Diagnóstico
**CA:** Dado el código de `dev`, cuando se revisa la web del ciclo central a 1280 px, entonces queda escrito qué se ve y qué hay de responsive, con capturas miradas.
**DoD:** `evidencia/diagnostico.md` + capturas «antes» generadas y miradas.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Capturas «antes» del ciclo central a 1280 px reproduciendo el marco web + informe | informe con hallazgos y rutas:línea | `flutter test test/capturas/escritorio --update-goldens --dart-define=FASE=antes` en verde + `evidencia/diagnostico.md` | HECHO |

## H2 — Shell de escritorio
**CA:** Dada una ventana web ≥ 1024 px dentro del shell, cuando se abre cualquier pestaña, entonces hay un menú lateral fijo (no plegable, cada entrada con ícono, sin «Inicio»), el contenido no pasa de su ancho máximo y no hay barra inferior; por debajo de 1024 px la barra inferior y el layout siguen idénticos.
**DoD:** tests de widget por ancho en verde; `dart analyze --fatal-infos` limpio.
**Estado:** HECHO

### H2.S1 — Corte, marco y menú
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Corte de escritorio (`esEscritorio`) y liberación del marco de teléfono solo en rutas del shell | ≥1024 + web + shell → sin marco; resto → marco como hoy | `flutter test test/widget/escritorio_marco_test.dart` en verde | HECHO |
| H2.S1.M2 | Menú lateral fijo con secciones e íconos, foco y hover | todas las entradas con ícono, sin «Inicio», sin plegado, navega | `flutter test test/widget/menu_lateral_test.dart` en verde | HECHO |
| H2.S1.M3 | `ShellPrincipal` bifurca por ancho; contenido con ancho máximo por composición de ruta | 360/412/768 → barra; 1280/1440 → menú y sin barra | `flutter test test/widget/shell_por_ancho_test.dart test/widget/pestanas_test.dart` en verde | HECHO |

## H3 — Pantallas del ciclo central
**CA:** Dada la web en escritorio, cuando se abre cada pantalla del ciclo central, entonces su composición es de escritorio (columnas, tabla o grilla donde aporta; columna de lectura en formularios).
**DoD:** capturas por pantalla a 1280/1440/768 × claro/oscuro miradas; tests de widget dirigidos.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Inicio/billetera en dos columnas (saldo y pasanakus · movimientos) | a 1280 hay dos columnas; a 412 una | `flutter test test/widget/escritorio_pantallas_test.dart` | HECHO |
| H3.S1.M2 | Movimientos en tabla (inicio y extracto) | a 1280 tabla con encabezados Fecha/Concepto/Monto; a 412 filas de hoy | `flutter test test/widget/escritorio_pantallas_test.dart` (grupo «movimientos»; desvío: el test vive junto a los demás de pantallas) | HECHO |
| H3.S1.M3 | Grupos en grilla | a 1280 las tarjetas van en 2+ columnas | `flutter test test/widget/escritorio_pantallas_test.dart` | HECHO |
| H3.S1.M4 | Detalle del grupo con orden de cobro e integrantes al costado | a 1280 dos columnas; a 412 igual que hoy | `flutter test test/widget/escritorio_pantallas_test.dart` | HECHO |
| H3.S1.M5 | Aporte, cobro y perfil en columna de lectura centrada (desde el shell, sin tocar sus archivos) | ancho de contenido ≤ ancho de lectura | assert en `shell_por_ancho_test.dart` + capturas | HECHO |

## H4 — Verificación y entrega
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Capturas «después» 1280/1440/768 × claro/oscuro, miradas, con rúbrica `ui-quality-review` | sin hallazgos bloqueantes | `flutter test test/capturas/escritorio --update-goldens --dart-define=FASE=despues` + `evidencia/revision-visual.md` | HECHO |
| H4.S1.M2 | Gates: analyze, tests dirigidos y de regresión del shell, lint | todo en verde | salidas en `evidencia/gates.txt` (desvío: en vez de `yarn lint` —sin `node_modules` en el worktree— el script `lint` de `@aportaya/movil` y `@aportaya/diseno-flutter`, que es lo que `turbo run lint` ejecuta en esos dos workspaces) | HECHO |
| H4.S1.M3 | PR a `dev` (sin merge) | PR abierto | `gh pr view` → #589 OPEN (`evidencia/pr.json`) | HECHO |

## H5 — Correcciones de la revisión REV-D (FAIL al #589)
**CA:** Dado el informe `REVISION.md` (rama `claude/rev-d-web`), cuando se corrigen sus hallazgos, entonces el menú de escritorio existe para el lector de pantalla, el foco va del menú al contenido, cada página lleva su ancho, la campana conserva el menú y las acciones van en fila.
**DoD:** `evidencia/gates-rev-d.txt` (analyze, lint, 120 tests, 48 capturas) + capturas miradas.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | R-D-01: contenido en su propio contenedor semántico; test semántico en la app a 1280 | cada entrada tiene nodo con tap | `flutter test test/widget/shell_por_ancho_test.dart` (R-D-01/02) | HECHO |
| H5.S1.M2 | R-D-02: el logo con acción tap accesible | nodo del logo con tap | idem | HECHO |
| H5.S1.M3 | R-D-04: orden de foco menú → contenido | Tab ×(entradas+1) en el menú, la siguiente en el contenido | idem (R-D-04) | HECHO |
| H5.S1.M4 | R-D-05: ancho por página (transición), no por shell | la de abajo no cambia de ancho al apilar | idem (R-D-05) | HECHO |
| H5.S1.M5 | R-D-06: avisos, alianzas e identidad requerida con menú, sin marco | bandeja con menú y ≤ 720 | idem (R-D-06) + `escritorio_marco_test.dart` | HECHO |
| H5.S1.M6 | R-D-07: acciones en fila (grupo, mis grupos) y pagar cerca del contenido | capturas sin píldoras apiladas ni botón al pie | capturas `grupo`, `mis-grupos`, `aportar` miradas | HECHO |
| H5.S1.M7 | R-D-08: `shell.dart` con margen (133 líneas) y punto de extensión para Tienda | `verificar_frontend.py movil` OK | `evidencia/gates-rev-d.txt` | HECHO |
| H5.S1.M8 | Bajas R-D-09 a R-D-12 (vigilante, literales, barra de activo, fila de tabla) | — | analyze + tests + capturas | HECHO |
| H5.S1.M9 | R-D-15 (pasada 2): con diálogo u hoja abiertos el menú no recibe puntero, sale del foco y de la semántica (`emergentes.dart`, observador en cada navegador) | no navega, Tab no sale, el lector no lo ve | `flutter test test/widget/escritorio_modal_test.dart` | HECHO |
| H5.S1.M10 | R-D-16: en la bandeja queda encendida la entrada de abajo | «Mis grupos» activa sobre la bandeja | idem | HECHO |
| H5.S1.M11 | R-D-19 (pasada 3): el menú se apaga solo por emergentes vivas y a la vista; se reevalúa tras cada cambio de ruta | 3 tests (URL a otra rama, salir del shell y volver, rama A→B→A) | `flutter test test/widget/escritorio_modal_test.dart` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Conflictos con CORR-A/B/C | merge trabado | cambios de pocas líneas en archivos ajenos (`cuerpo_de_saldo.dart`, `lista_del_extracto.dart`, `seccion_del_grupo.dart`, `shell.dart`), declarados; el resto en archivos nuevos |
| Sin navegador automatizado | peldaño máximo `VERIFIED_FUNCTIONAL_ONLY` | capturas por test de widget; Pablo revisa en la web real |
| Cambio de ancho durante un `push` dentro de la rama | salto de ancho de la página de abajo | aceptado y declarado; se revisa en navegador real |
