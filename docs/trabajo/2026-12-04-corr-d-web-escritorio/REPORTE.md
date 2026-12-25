> **AVANCE: 23 / 23 — 100 %.**

# Reporte — CORR-D: la web del participante adaptada a escritorio (H7, alcance D2)

- Fecha: 2026-12-04 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/corr-d-web-escritorio` · PR #589 a `dev`, sin mergear.
- Peldaño: TESTED, con capturas de widget miradas = VERIFIED_FUNCTIONAL_ONLY (sin navegador real).
- Escrito por la orquestadora con el texto que devolvió la ejecutora: el entorno no deja que un subagente escriba REPORTE.md.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Diagnóstico (marco de teléfono, sin corte de escritorio) | `flutter test test/capturas/escritorio --update-goldens --dart-define=FASE=antes` | PASS · evidencia/diagnostico.md |
| H2.S1.M1 | Corte esEscritorio y marco retirado solo en el shell | `flutter test test/widget/escritorio_marco_test.dart` | PASS (7) |
| H2.S1.M2 | Menú lateral fijo, con íconos, sin Inicio, navegable por teclado | `flutter test test/widget/menu_lateral_test.dart` | PASS (5) |
| H2.S1.M3 | Shell por ancho | `flutter test test/widget/shell_por_ancho_test.dart test/widget/pestanas_test.dart` | PASS |
| H3.S1.M1–M4 | Billetera en columnas, movimientos en tabla, grupos en grilla, grupo con turnos al costado | `flutter test test/widget/escritorio_pantallas_test.dart` | PASS |
| H3.S1.M5 | Aporte, cobro y perfil en lectura de 720 px | shell_por_ancho_test + capturas | PASS |
| H4.S1.M1 | 42 capturas miradas, rúbrica 14/16 | FASE=despues | PASS · evidencia/revision-visual.md |
| H4.S1.M2 | analyze, lint de los workspaces y 85 tests | evidencia/gates.txt | PASS |
| H4.S1.M3 | PR | `gh pr view 589` | OPEN · evidencia/pr.json |
| H5.S1.M1 | R-D-01: el menú existe para el lector (contenido en contenedor semántico propio) | `flutter test test/widget/shell_por_ancho_test.dart` («R-D-01/02») | PASS · evidencia/gates-rev-d.txt |
| H5.S1.M2 | R-D-02: el logo con acción tap en la semántica | idem | PASS |
| H5.S1.M3 | R-D-04: Tab recorre logo + 8 entradas y recién después entra al contenido; si nada tiene foco, el primer Tab va al logo; al elegir con teclado el foco vuelve a la entrada | idem («R-D-04») | PASS |
| H5.S1.M4 | R-D-05: cada página lleva su ancho (`ancho_por_pagina.dart`, en la transición de la ruta); la de abajo no cambia al apilar ni al desapilar | idem («R-D-05») | PASS |
| H5.S1.M5 | R-D-06: menú movido por encima del navegador (`EscritorioDeLaApp`); avisos, `/alianzas/…` e identidad requerida con menú y columna de lectura | idem («R-D-06») + `escritorio_marco_test.dart` | PASS · captura `bandeja` |
| H5.S1.M6 | R-D-07: botones del grupo en fila y a su ancho; organizar/unirse en fila con su aviso; «Pagar mi cuota» debajo del contenido | capturas `grupo`, `mis-grupos`, `aportar` (1280/1440) miradas | PASS |
| H5.S1.M7 | R-D-08: `shell.dart` 199 → 133 líneas (transición de rama a `rama_con_transicion.dart`); Tienda: `/alianzas/tienda` no está en `dev`, punto de extensión documentado en `destinos_de_escritorio.dart` | `verificar_frontend.py movil` | TODO OK |
| H5.S1.M8 | Bajas: R-D-09 (cuerpo del shell en el mismo lugar), R-D-10 (380 → `anchoMinimoDeTarjeta`, ancho del logo con nombre), R-D-11 (barra de marca en la entrada activa), R-D-12 (cada fila de la tabla se lee entera) | analyze + 120 tests + 48 capturas | PASS |
| H5.S1.M9 | R-D-15 (REV-D pasada 2, Alta): con un diálogo o una hoja modal abiertos, el menú queda detrás de la barrera: no navega con clic, Tab no sale del modal, el lector no lo ve. Cada navegador (raíz y 4 ramas) lleva un observador de rutas emergentes (`navegacion/escritorio/emergentes.dart`) | `flutter test test/widget/escritorio_modal_test.dart` (hoja y diálogo) | PASS · evidencia/gates-rev-d-pasada2.txt («+123: All tests passed!») |
| H5.S1.M10 | R-D-16: sobre la bandeja sigue encendida la entrada de la pantalla de abajo | idem | PASS |
| H5.S1.M11 | R-D-19 (REV-D pasada 3, Alta): una hoja que quedó en un navegador descartado o en una rama de fondo ya no apaga el menú (`isActive` + `TickerMode` del navegador; se vuelve a mirar después de cada cambio de ruta). Rama A→B→A: en B el menú anda; al volver a A la hoja sigue abierta (la rama conserva su pila) y el menú vuelve a quedar detrás. Los 3 tests fallan con la lógica anterior (comprobado) | `flutter test test/widget/escritorio_modal_test.dart` | PASS · evidencia/gates-rev-d-pasada3.txt («+126: All tests passed!») |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Escritorio para el resto de las pantallas | TODO | D2: build siguiente |
| Tablet 600–1023 | TODO | AD2 |
| Texto de la guía «barra de abajo» | TODO | fuera de alcance |
| Revisión en navegador real | TODO | Pablo, en TEST |

## Evidencia
evidencia/gates-rev-d.txt (tras REV-D: analyze «No issues found!», lint OK ×2, «+120: All tests passed!», capturas «+48: All tests passed!») · evidencia/diagnostico.md · evidencia/gates.txt (analyze «No issues found!», lint «TODO OK» ×2, «+85: All tests passed!», capturas «+42: All tests passed!») · evidencia/tests-primera-corrida.txt · evidencia/revision-visual.md · evidencia/pr.json · capturas PNG no versionadas.

## No cubierto
Navegador real (hover, rueda, redimensionar en vivo cruzando 1024, zoom al 200 %); estados de vacío, error y carga en escritorio; pantallas del shell fuera del ciclo central sin captura; goldens versionados sin tocar (no hizo falta Linux); `yarn lint` completo. Tras REV-D: R-D-13 (desborde con texto al 200 % en el error de `pantalla_de_saldo.dart`, preexistente) y R-D-14 (sin «volver» en interiores abiertas por el menú o enlace) quedan anotadas, sin corregir. R-D-17 (`/` con sesión da «Ruta no encontrada», preexistente) y R-D-18 («Revisar mi verificación» es parte del aviso de la segunda acción y queda bajo su columna) quedan anotadas. El menú bajo un modal no se oscurece (no hay token de velo); solo se apaga. Las hojas reales `HojaDeConfirmacion` y `CampoDeSeleccion` no se probaron dentro de su pantalla: el test usa `showModalBottomSheet` y `showDialog`, el mismo mecanismo. Lector de pantalla real (VoiceOver/NVDA): no probado; lo verificado es el árbol semántico de Flutter.

## Desvíos del plan
Lint por workspace en vez de `yarn lint` (el worktree no tenía node_modules). El test de tabla quedó dentro de escritorio_pantallas_test. Ajustes tras la revisión visual: aire lateral, pagar y las acciones de grupos en la columna principal, grilla con mínimo de 380 (tests y capturas vueltos a correr). Sustituto de flock sobre el mismo candado. Corregido un bug de setState durante la construcción, con su test. Tras REV-D: el menú pasó del shell al `builder` de la app (por encima del navegador) y `ShellDeEscritorio` se eliminó.

## Riesgos residuales
Conflictos con CORR-A y CORR-C (archivos listados en el PR). Una entrada nueva de la barra no aparece sola en el menú (Tienda #588: sumarla en `destinos_de_escritorio.dart` al mergear). Conflicto con #588 en `seccion_del_grupo.dart`: `AccesoAlTraspaso` va en la lista `principal`. En el grupo, «Cobrar mi turno» (`AccesoAlCobro`, CORR-A) sigue a todo el ancho de su columna. El ancho por página depende del nombre de la ruta (`anchoParaPagina`): una ruta renombrada cae en lectura.

## Decisiones y ambigüedades
AD1 el logo hace de Inicio · AD2 la tablet queda con el marco · AD3 solo web, el iPad igual · AD4 CORR-C suma su entrada al menú. Crear y unirse a un grupo quedan fuera del menú porque dependen de topes. Todo a confirmar con Pablo.

Procesos en background al cerrar: ninguno.
