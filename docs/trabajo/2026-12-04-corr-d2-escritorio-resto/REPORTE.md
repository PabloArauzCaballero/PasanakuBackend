> **AVANCE: 9 / 9 — 100 %.**

# Reporte — CORR-D2: escritorio para el resto de las pantallas de la web del participante

- Fecha: 2026-12-04 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/corr-d2-escritorio-resto` · PR #603 (draft) a `dev`, sin mergear.
- Peldaño: `VERIFIED_FUNCTIONAL_ONLY` (tests de widget + capturas de widget miradas; sin navegador real). No es `REGRESSION_VERIFIED`: falta la CI del PR y la revisión en navegador.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Inventario real de las rutas fuera del shell y su composición | `git grep -n "path:"` | PASS · `evidencia/inventario-rutas.txt` |
| H2.S1.M1 | `composicionDe` / `composicionDeCamino`: marco, con menú o entrada por ruta | `flutter test test/widget/escritorio_resto_test.dart --plain-name "clasificación"` | PASS «+22» · `evidencia/h2s1m1.txt` |
| H2.S1.M2 | `/pasanaku/escanear`, `/identidad/verificar`, `/sesion/verificacion`: menú + lectura ≤ 720 a 1280; sin menú y 412 a 412 | `… --plain-name "con menú"` | PASS «+6»; con el `shell_a_la_vista.dart` de `dev`, 3 en rojo · `evidencia/h2s1m2.txt` |
| H2.S1.M3 | `ColumnaDeEntrada` (480 × alto, sin menú ni marco) en portada, tour, ingreso, registro, pautas, MFA, contrato, bienvenida, invitación; 412 igual; 768 marco 430; app compilada sin cambios | `… --plain-name "entrada"` + regresión de escritorio | PASS «+31»; regresión «+100» · `evidencia/h2s1m3.txt` |
| H2.S1.M4 | Tab cae en un control dentro de la columna; contraste AA en claro y oscuro | `… --plain-name "a11y"` | PASS «+9» · `evidencia/h2s1m4.txt` |
| H3.S1.M1 | 104 capturas (12 pantallas × 1280/1440/768/412 × claro/oscuro + estados), 9 miradas | `flutter test test/capturas/escritorio_resto --update-goldens` | PASS «+104» · `evidencia/revision-visual.md` |
| H3.S1.M2 | Gates | `evidencia/gates.txt` | PASS (ver Evidencia) |
| H3.S1.M3 | PR draft | `gh api …/pulls/603` | `draft: true` · `evidencia/pr.json` |
| H3.S1.M4 | Este reporte + comentario de cierre en #603 | — | escrito / publicado |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Grilla de escritorio de la tienda de aliados | TODO (AD7) | ver el diff de `claude/corr-c-h5-compra` (hoy no existe en `origin`) o que se mergee |
| Cámara del alta en escritorio (`/registro/camara`, `/registro/prueba-de-vida`) | TODO (AD6) | decisión de Pablo + prueba en navegador con cámara real |
| Tablet 600–1023 | TODO (AD2) | build siguiente |
| Revisión en navegador real | TODO | Pablo, en TEST |

## Evidencia
```text
$ (apps/movil) flutter analyze → No issues found!   · dart analyze --fatal-infos → No issues found!
$ (packages/diseno_flutter) flutter analyze → No issues found!
$ (apps/movil) flutter test test/unidad test/widget test/contrato test/identidad test/pasanaku test/billetera test/navegacion → 03:16 +1318: All tests passed!
$ (apps/movil) flutter test test/goldens → 00:54 +294: All tests passed!     · test/a11y → +6: All tests passed!
$ (packages/diseno_flutter) flutter test test/unidad test/widget → +195 · test/goldens → +20 · test/a11y → +16 (All tests passed!)
$ yarn lint → Tasks: 10 successful, 10 total (movil y diseno-flutter: «TODO OK»)
$ (apps/movil) flutter test   (todo test/) → +1790 ~1 -1779: las 1779 en test/capturas/** (sin PNG de referencia, ver No cubierto)
```
Archivos: `evidencia/entorno.txt`, `inventario-rutas.txt`, `h2s1m1..4.txt`, `gates.txt`, `revision-visual.md`, `pr.json`, `capturas/` (PNG no versionados).

## No cubierto
- Navegador real: hover, rueda, redimensionar cruzando 1024, zoom 200 %, lector de pantalla real. El indicador de foco no se capturó (solo se comprobó dónde cae el foco).
- `flutter test` sobre todo `test/` no queda en verde: 1779 (app) y 16 (diseño) fallas, todas en `test/capturas/**`, que son generadores de evidencia con `--update-goldens` cuyos PNG no se versionan; la CI no los corre. Clasificado TEST/ENVIRONMENT, preexistente, no tocado.
- Goldens: sin Docker; se corrieron en Linux en modo comparación sin regenerar (verdes). El juez es el job «App — goldens (Linux)» del PR.
- Las capturas de `unirse` muestran los nombres de campo del ejemplo del contrato y su estado `error` se ve como `datos` (adaptador de capturas con sesión anónima): el estado de error de la invitación en escritorio no se vio.
- `/registro/subida` y `/registro/estado` (necesitan `?usuario=`) solo tienen la prueba de clasificación, no de widget.
- Transición en vivo entre composiciones (p. ej. del ingreso al shell tras iniciar sesión) solo se ejerce en tests por ruta, no animada en navegador.

## Desvíos del plan
- La prueba de CORR-D `escritorio_marco_test.dart` afirmaba que `/identidad/contrato` seguía en el marco (OUT de CORR-D). Ahora es columna de entrada (IN de CORR-D2): la aserción se actualizó, sigue verificando que no hay menú.
- En H2.S1.M1 `rutaConEscritorio` quedó en «solo con menú» hasta que existió la columna (M3), para que ningún commit intermedio mostrara el menú sin sesión.
- Entorno: Flutter 3.44.8 instalado por `git clone`; clientes Dart con `./gradlew generateOpenApiClients` + `generar-clientes.sh`; tokens con `a-dart.mjs`; yarn 4.18.0 vía `COREPACK_NPM_REGISTRY` (repo.yarnpkg.com bloqueado). Los clientes regenerados (`clientes/dart/…`) no se commitearon.
- Trabajé en un worktree (`/home/user/corr-d2`): el checkout original tenía `gradlew.bat` modificado por fin de línea y no se tocó.

## Riesgos residuales
- La clasificación es por camino: una ruta nueva fuera del shell cae en el marco hasta sumarla a `shell_a_la_vista.dart` (es el comportamiento seguro, probado con `/una/ruta/nueva`).
- `escritorio_de_la_app.dart` quedó en 184 líneas (límite 200).
- `/pasanaku/unirse/:codigo` con sesión va sin menú (AD8).

## Decisiones y ambigüedades (confirmar con Pablo)
- AD5 — Entrada en escritorio = columna de 480 sin menú y sin panel de marca (la portada ya trae su banda).
- AD6 — Cámara del alta en el marco.
- AD7 — Tienda sin tocar por posible choque con `claude/corr-c-h5-compra`.
- AD8 — Invitación siempre en columna de entrada, con o sin sesión.
- Se mantienen AD1–AD4 de CORR-D.

Procesos en background al cerrar: ninguno.
