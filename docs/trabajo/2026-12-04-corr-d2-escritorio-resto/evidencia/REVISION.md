# Revisión independiente — PR #603 (CORR-D2)

> **VEREDICTO: PASS — 0 FAIL, 0 BLOCKED.** Re-ejecuté cada DoD y los 9 controles obligatorios; ningún hallazgo bloqueante. 3 observaciones no bloqueantes al final.

- Fecha: 2026-12-04 · Rama revisada: `claude/corr-d2-escritorio-resto` @ `75dbe9960` · Base: `origin/dev` @ `e01b749e0`
- Entorno: Linux (contenedor de nube), Flutter 3.44.8 (`git clone -b 3.44.8 --depth 1`), Dart 3.12.2. Tokens y clientes Dart regenerados como la CI (`yarn workspace @aportaya/tokens build`, `./gradlew generateOpenApiClients --no-parallel`, `yarn workspace @aportaya/{diseno-flutter,movil} build`). Docker no hizo falta: ningún golden versionado se regeneró.
- Revisora: no escribí código de producto. Los tests propios de la revisión vivieron fuera del árbol versionado (scratch) y se describen abajo.
- Peldaño de la revisión: `VERIFIED_FUNCTIONAL_ONLY` + capturas miradas (sin navegador real, igual que el PR).

## DoD por microtarea

| ID | veredicto | mi comando | mi salida recortada | motivo |
|---|---|---|---|---|
| H1.S1.M1 | PASS | `git grep -n "path:"` vs `evidencia/inventario-rutas.txt` + clasificación | las 15 rutas fuera del shell figuran con composición | inventario coincide con el router |
| H2.S1.M1 | PASS | `flutter test test/widget/escritorio_resto_test.dart --plain-name "clasificación"` | `00:00 +22: All tests passed!` | igual a lo declarado (+22) |
| H2.S1.M2 | PASS | `… --plain-name "con menú"` | `00:01 +6: All tests passed!` | igual (+6) |
| H2.S1.M3 | PASS | `… --plain-name "entrada"` | `00:03 +31: All tests passed!` | igual (+31) |
| H2.S1.M4 | PASS | `… --plain-name "a11y"` | `00:02 +9: All tests passed!` | igual (+9); además mi barrido propio (control 3) |
| H3.S1.M1 | PASS | `flutter test test/capturas/escritorio_resto --update-goldens` | `00:20 +104: All tests passed!` (96 + 8 estados; PNG ignorados por `.gitignore`) | miré ingreso 1280 oscuro, escanear 1280 claro, estados de unirse y verificación de sesión: sin defectos nuevos |
| H3.S1.M2 | PASS | ver control 8 | analyze ×3 «No issues found!», movil +1318/+294/+6, diseño +195/+20/+16, `yarn lint` 10/10 | mismos números que `gates.txt` |
| H3.S1.M3 | PASS (obs.) | `gh api repos/…/pulls/603` | `state=open draft=false` | `pr.json` registró `draft:true`; el 2026-12-04T20:06:44Z la cuenta autora lo pasó a «ready for review» (timeline). Cambio deliberado, no defecto |
| H3.S1.M4 | PASS | `head -1 REPORTE.md`; `grep "^## "` | `> **AVANCE: 9 / 9 — 100 %.**`; Completado / A medias / Pendiente / Evidencia / No cubierto / Desvíos / Riesgos / Decisiones | reporte con las 3 secciones y el avance primero |

## Controles obligatorios de la revisora

| ID | veredicto | mi comando | mi salida recortada | motivo |
|---|---|---|---|---|
| C1 teléfono y tablet idénticos a dev (AD2, AD3) | PASS | test propio `igualdad_test.dart` (scratch): 15 rutas fuera del shell (portada, tour, ingreso, mfa, registro, pautas, subida, estado, cámara, contrato, bienvenida, unirse, escanear, verificar-identidad, verificación-de-sesión) × 412/600/768/1023 × claro/oscuro + app nativa a 1280 + vacío/peorCaso/cargando/error a 412 = 195 PNG. `--update-goldens` con `lib/navegacion/escritorio/` de `origin/dev`; luego comparación con `lib` de la rama | `00:32 +184 -11` · `grep -c GOLDEN` → `0` (ninguna diferencia de píxeles). Las 11 rojas son todas `camara`: `Bad state: Este dispositivo no tiene cámara disponible.`, idénticas en dev (excepción asíncrona del plugin, no golden) | **píxel a píxel igual a dev** en 412, 600, 768, 1023 y nativo 1280. Control de sensibilidad: con un PNG cambiado (`ingreso_412_claro`, `camara_412_claro`) el test falla con «Pixel test failed» |
| C2 menú a 1280 | PASS | test propio `zz_revisora_test.dart` en `/pasanaku/escanear`, `/identidad/verificar`, `/sesion/verificacion` × claro/oscuro | `+24: All tests passed!` (junto con C3) | `MenuLateral` en x=0; todas las `EntradaDelMenu` de `seccionesDelMenu` con su ícono; sin «Inicio», sin `ExpansionTile`, `Drawer`, `Icons.menu` ni `expand_more` |
| C3 foco, teclado, AA, claro/oscuro | PASS | mismo test: las 3 con menú + 9 de entrada × claro/oscuro: `textContrastGuideline`, `labeledTapTargetGuideline`, 25/12 pulsaciones de Tab | `00:06 +24: All tests passed!` | contraste AA y objetivos con nombre en las 24 combinaciones (el PR solo cubría 3 de entrada y 2 con menú en oscuro); Tab llega al menú y al contenido; en entrada el foco nunca sale de la columna de 480. Foco visible: captura tras Tab en `/ingreso` oscuro muestra el realce de «Entrar con mi correo» (lo pone el tema, sin cambios) |
| C4 cuatro estados | PASS | C1 (vacío/peorCaso/cargando/error a 412 iguales a dev) + capturas del PR a 1280 | `estados/verificacion-de-sesion__error__1280__claro.png`: «Algo salió mal… / Volver a intentar» con menú; `unirse__cargando`: «Verificando tu invitación…» en la columna | el contenido de cada pantalla no se tocó y a 412 es idéntico; a 1280 se ve el mismo estado en la nueva composición |
| C5 ≤200 líneas, tokens | PASS | `wc -l` de lo tocado en `lib`; `python3 scripts/verificar_frontend.py movil`; grep de literales | 44 / 56 / 184 / 82 líneas; `TODO OK` («sin literal de diseño», «ningún archivo de más de 200 líneas») | `ColumnaDeEntrada` usa `t.surface2`, `t.border`, `Borde.fino`; `anchoDeEntrada` vive en `corte.dart` junto a `anchoDeLectura`. `escritorio_resto_test.dart` tiene 250 líneas: el gate es de `apps/movil/lib` (skill `pasanaku-ui-componentes` §46) y dev ya tiene 63 tests > 200 |
| C6 sin backend, Kong ni tienda | PASS | `git diff --name-only origin/dev...HEAD` filtrado; `comm` con `origin/claude/corr-c-h5-compra` | 0 archivos fuera de `apps/movil/{lib/navegacion/escritorio,test}` y la carpeta del trabajo; 0 archivos en común con corr-c-h5-compra (que no toca `apps/movil/lib`) | sin `servicios/`, `infra/`, `sql/`, `pantallas/**` |
| C7 rechazo automático | PASS | `git diff` buscando borrados, `skip`, aserciones quitadas, binarios, secretos; `bash scripts/ci/sin_capturas.sh` | 0 borrados; 1 aserción reemplazada; 0 binarios; `sin_capturas: OK`; token del test = JWT sintético `alg: none` | `escritorio_marco_test.dart`: `expect(rutaConEscritorio(router), isFalse)` → `composicionDe == entrada` + `isTrue` + sigue `MenuLateral findsNothing`: cambio exigido por el requisito, no debilitado. Ningún golden versionado cambió |
| C8 gates | PASS | `flutter analyze` (movil, diseño), `dart analyze --fatal-infos`, `test:front`/`test:goldens`/`test:a11y` de ambos, `yarn lint` | `No issues found!` ×3 · movil `+1318` `+294` `+6` · diseño `+195` `+20` `+16` · `Tasks: 10 successful, 10 total` · todos EXIT=0 | todo verde |
| C9 «Release iOS (macOS)» | PASS (preexistente) | `gh api …/actions/jobs/145347227223/logs` (PR) vs `…/145300940265/logs` (dev `e01b749e0`) | ambos: `deep_link_test 02 deep link con la app abierta navega sin reiniciar: FAILED` · `«Invitación al grupo» no se vio en ~10 s · ruta: /portada` · `xcodebuild exited with code 65`; 1 PASSED / 1 FAILED en los dos | mismo test, mismo mensaje, mismo código: BR-22, no lo introduce el PR (además la composición nueva solo corre con `kIsWeb`, y C1 prueba la app nativa idéntica). El resto de los checks: verde o `skipped` por impacto |

## Observaciones no bloqueantes

1. **Arnés de capturas (preexistente, `test/capturas/rediseno/matriz.dart`)**: `salir()` llama `t.takeException()` y se traga un fallo de `matchesGoldenFile`. Lo comprobé: con un PNG distinto el test pasaba hasta que tomé la excepción justo después del golden. No afecta a la CI (esas capturas no son goldens versionados), pero el «sin excepción» de `escritorio_resto_capturas_test.dart` solo mira lo ocurrido antes de la foto.
2. **`unirse` en estado «error» (preexistente)**: la captura muestra los textos de ejemplo del contrato (`nombre`, `montoAporte moneda`) y no una pantalla de error; idéntica a dev a 412. El escenario de error del adaptador no llega a esa pantalla: falta evidencia real del estado de error de la invitación (fuera del alcance de CORR-D2).
3. **H3.S1.M3**: el PR ya no es draft (lo pasó la cuenta autora). Sin merge.

## No cubierto
- Navegador real (Chrome/Safari) y lector de pantalla: lo ejercitado son tests de widget y capturas en el motor de test.
- Tablet: probado que queda **igual** a dev (C1); no hay composición de tablet (AD2, fuera de alcance).
- Cámara del alta en escritorio (AD6) y grilla de la tienda (AD7): fuera de alcance, siguen en el marco y en la columna de lectura como en dev.
