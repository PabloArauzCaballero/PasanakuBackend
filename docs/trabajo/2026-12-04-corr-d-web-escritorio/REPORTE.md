> **AVANCE: 12 / 12 — 100 %.**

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
evidencia/diagnostico.md · evidencia/gates.txt (analyze «No issues found!», lint «TODO OK» ×2, «+85: All tests passed!», capturas «+42: All tests passed!») · evidencia/tests-primera-corrida.txt · evidencia/revision-visual.md · evidencia/pr.json · capturas PNG no versionadas.

## No cubierto
Navegador real (hover, rueda, redimensionar en vivo cruzando 1024, zoom al 200 %); estados de vacío, error y carga en escritorio; pantallas del shell fuera del ciclo central sin captura; goldens versionados sin tocar (no hizo falta Linux); `yarn lint` completo.

## Desvíos del plan
Lint por workspace en vez de `yarn lint` (el worktree no tenía node_modules). El test de tabla quedó dentro de escritorio_pantallas_test. Ajustes tras la revisión visual: aire lateral, pagar y las acciones de grupos en la columna principal, grilla con mínimo de 380 (tests y capturas vueltos a correr). Sustituto de flock sobre el mismo candado. Corregido un bug de setState durante la construcción, con su test.

## Riesgos residuales
Conflictos con CORR-A y CORR-C (archivos listados en el PR). Una entrada nueva de la barra no aparece sola en el menú. Salto de ancho al apilar pantallas dentro de una rama. shell.dart en 199 líneas.

## Decisiones y ambigüedades
AD1 el logo hace de Inicio · AD2 la tablet queda con el marco · AD3 solo web, el iPad igual · AD4 CORR-C suma su entrada al menú. Crear y unirse a un grupo quedan fuera del menú porque dependen de topes. Todo a confirmar con Pablo.

Procesos en background al cerrar: ninguno.
