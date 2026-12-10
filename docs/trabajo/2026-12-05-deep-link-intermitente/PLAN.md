# Plan — Causa raíz del intermitente `deep_link_test 02` (Release iOS)

- Fecha: 2026-12-05 · Repos afectados: PasanakuBackend (`apps/movil`, `.github/workflows/ci.yml` solo en la rama de diagnóstico) · Predecesor: intento 2026-11-21 (commits `7034244c3`, `1dacc4bec`)
- Resultado observable: con la app abierta en la portada, un enlace `aportaya://unirse/<codigo>` abierto por el SO lleva a «Invitación al grupo» en el 100 % de las corridas del job `Release iOS (macOS)`.
- Kill-test: relanzar el job `Release iOS` 5 veces sobre el head del arreglo; una sola falla de `02 deep link con la app abierta navega sin reiniciar` demuestra que NO está hecho.

## Alcance
- IN: diagnóstico (log nativo en `ios/Runner/SceneDelegate.swift` / `AppDelegate.swift`, log Dart de `didPushRouteInformation`, variante del test que repite el enlace) en la rama `claude/celular-deep-link-intermitente` + PR draft; arreglo en producto o test según la causa demostrada; PR (no draft) del arreglo a `dev`; `REPORTE.md`.
- OUT: subir timeouts, reintentos, `skip`, debilitar aserciones (regla 80.5); el resto de la suite Patrol; firma/TestFlight; cualquier servicio backend; mergear.
- Ambigüedades registradas:
  - A1: «5 corridas seguidas» — supuesto: 5 ejecuciones del job `Release iOS` (rerun del job) sobre el MISMO head SHA del PR del arreglo. Confirmar con Pablo (dueño del repo).
  - A2: la rama de diagnóstico puede recortar CI (solo deep link) para ahorrar tiempo de macOS — supuesto: permitido SOLO en la rama de diagnóstico, nunca en el arreglo.

## Hechos de partida (DISCOVERED)
- `integration_test/deep_link_test.dart:26-34` — test 02: `arrancarApp($)` → «Crear mi cuenta» visible → `$.native.openUrl` → `esperarVisibleConDiagnostico`.
- Test 01 NO ejercita el SO: pasa la URI como `AppAportaYa(inicial:)` → `GoRouter.initialLocation` (`lib/app.dart:99`, `lib/navegacion/rutas.dart:41`).
- Log job 145647598410 (proceso app `Runner[45251]`): `11:15:05.218 Received action(s) in scene-update: UIOpenURLAction` y después NINGUNA línea `Enlace recibido por el enrutador` (sí aparece en el proceso del test 01), ni `Failed to handle route information in Flutter.` ni `Timeout waiting for first frame`. Diagnóstico: `en el árbol: 0 · ciclo de vida: null · ruta: /portada`.
- Flutter 3.44.8 (fuentes, tag `3.44.8`): `FlutterSceneLifeCycle.mm:289-318` → `handleDeeplink` → `FlutterEngine.mm:1606 sendDeepLinkToFramework` (espera primer frame 3 s, invoca `pushRouteInformation`). Dart: `widgets/binding.dart:1279 _handlePushRouteInformation` recorre observers en orden de alta; el primero que devuelve `true` consume.
- go_router 17.5.0 `information_provider.dart:255-283`: el provider se da de alta como observer al primer `addListener` y SIEMPRE devuelve `true`.
- Patrol iOS relanza la app por cada test (pid 45117 test 01, pid 45251 test 02): el GoRouter del test 01 no vive en el proceso del test 02.

## Hipótesis (falsables) y experimento más barato
| H | Hipótesis | Experimento | La mata |
|---|---|---|---|
| Ha | La URL llega a `scene:openURLContexts:` pero el engine no la reenvía (engine fuera de `flutterManagedEngines` o un plugin/fallback la consume) | log nativo antes/después de `super` en `SceneDelegate` + log Dart `didPushRouteInformation` | log nativo presente Y log Dart presente en la falla |
| Hb | La URL llega antes de que el Router registre su observer | log Dart con timestamp vs alta del router | log Dart posterior a la creación del router |
| Hc | El observer de un GoRouter anterior (test 01) la consume | — | pids distintos en el log existente (ya muerta) |
| Hd | `FlutterDeepLinkingEnabled`/escena desactiva el deep link | leer `Info.plist` + `isFlutterDeepLinkingEnabled` | clave ausente ⇒ YES por defecto; y pasa 2/5 ⇒ no es determinista |
| He | Carrera con «Wait for app to idle»/XCUI: `openUrl` vuelve antes de que UIKit entregue la URL y la app no la recibe | log nativo con timestamp | log nativo ausente en la falla aunque UIKit registre `UIOpenURLAction` |
| Hf | Otro `WidgetsBindingObserver` anterior al provider devuelve `true` y la consume | log Dart (observer registrado primero) + log del redirect | Dart recibe pero el redirect no registra |

## H1 — Causa raíz demostrada y arreglada
**CA:** Dado el job `Release iOS` sobre el head del arreglo, cuando se corre 5 veces, entonces `02 deep link con la app abierta navega sin reiniciar` pasa las 5 y la causa queda enunciada con log literal.
**DoD:** 5 run ids verdes pegados · `flutter analyze` y `flutter test` de `apps/movil` verdes · REPORTE.md con causa y clasificación 80.4.
**Estado:** HECHO — 5/5 en `Release iOS` sobre el head mergeado de #656 (68072af40)

### H1.S1 — Instrumentación y reproducción
**CA:** Dado el PR draft de diagnóstico, cuando el job corre, entonces hay al menos una falla y un éxito con los logs nativo y Dart presentes.
**DoD:** run ids + extractos del log.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Log nativo al recibir URL (esquema+host, nunca el código) | La línea `[enlace-diag]` aparece en el log del simulador | `gh api .../jobs/<id>/logs \| grep enlace-diag` → ≥1 línea | HECHO — `[enlace-diag] nativo escena openURLContexts aportaya://unirse` en jobs 145687518457 y 145716116052 (`evidencia/01`, `evidencia/02`) |
| H1.S1.M2 | Log Dart en `WidgetsBindingObserver.didPushRouteInformation` (mismo recorte) | La línea `[enlace-diag] dart` aparece | mismo grep → ≥1 línea | HECHO — `[enlace-diag] dart didPushRouteInformation aportaya://unirse` en ambos jobs |
| H1.S1.M3 | Variante del test que repite el enlace en caliente (solo rama de diagnóstico) + volcado del log siempre | El job vuelca el log aun en verde | grep en un job verde → líneas presentes | HECHO — job verde 145687518457 vuelca las marcas (`evidencia/01`) |
| H1.S1.M4 | PR draft a `dev` y reruns hasta ≥1 falla y ≥1 éxito instrumentados | Hay run id de falla y de éxito con logs | `gh api .../actions/runs/<id>/jobs` | HECHO — éxito run 47520892313 (job 145687518457) y falla run 47530948793 (job 145716116052), PR #628 |

### H1.S2 — Causa y arreglo
**CA:** Dado el log de la falla, cuando se compara con el éxito, entonces una única causa explica todos los síntomas (`ciclo de vida: null`, ruta `/portada`, 0 en árbol, sin `Enlace recibido`).
**DoD:** enunciado + extractos literales en REPORTE.md; arreglo verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Enunciar causa con log y clasificar (80.4) | Causa explica todos los síntomas | extracto en `evidencia/` | HECHO — causa en REPORTE.md §Causa raíz; `evidencia/02`; clase PRODUCT_BUG |
| H1.S2.M2 | Arreglo (producto o test) sin timeouts/reintentos/skip | `02` pasa | `flutter analyze` + `flutter test` exit 0 (en CI `frontend`) | HECHO — head de #631 (`0fa803e50`, mismo Swift que `ff2ed703d` de esta rama): `Frontend — Flutter y Angular` success y `Release iOS` success con `deep_link_test 02 … PASSED` (job 145780673714, `evidencia/04`) |
| H1.S2.M3 | Retirar instrumentación de diagnóstico del arreglo | diff del arreglo sin la variante ni el recorte de CI | `git diff origin/dev --stat` | HECHO — rama `claude/celular-deep-link-en-caliente`: solo `ios/Runner/SceneDelegate.swift` (+29) y `docs/trabajo/…`; sin `_soporte.dart`, sin test 03, sin `ci.yml` |
| H1.S2.M4 | 5 corridas verdes de `Release iOS` sobre el head del arreglo | 5/5 PASS | run ids pegados | HECHO — 5/5 sobre el head mergeado de #656 (68072af40, A1/A3): run 47557695786, jobs 145800795145, 146529561226, 146550091320, 146576420764, 146596932280, todos con `deep_link_test 01` y `02` passed (`evidencia/05-cinco-corridas-656-68072af.txt`). Además 5/5 sobre 0fa803e de #631 (mismo Swift; `evidencia/04-cinco-corridas-arreglo-0fa803e.txt`) |
| H1.S2.M5 | PR del arreglo (no draft) + cerrar PR draft + REPORTE.md | PR abierto, draft cerrado | `gh api repos/.../pulls/<n>` | HECHO — #656 mergeado a `dev` (96024c3d9, 2026-12-07); #628 (draft) cerrado; #631 cerrado sin mergear por duplicado de #656 (mismo `SceneDelegate.swift`); REPORTE.md escrito |
| H1.S2.M6 | (agregada 2026-12-05, descubierta en el camino) Arreglo + instrumentación en la rama de diagnóstico: el enlace llega rápido aunque la cola BACKGROUND siga demorada | `03 diag` 5/5 ok y `dart didPushRouteInformation` a ≤1 s del nativo mientras `cola BACKGROUND corrio a +N ms` es grande | grep `enlace-diag` del job | HECHO — job 145735520973: `03 diag` 5/5 ok, `didPushRouteInformation` a 2–100 ms del nativo, con `cola BACKGROUND` a +387…+4464 ms (`evidencia/03`) |

## Sesión 2 — rama `claude/celular-deep-link-arreglo` (2026-12-05, tarea programada)

- Punto de partida: `origin/dev` (`8a2643b8b`) + cherry-pick del arreglo nativo de #631 (`0fa803e50` → `ff2ed703d`). No se duplica ni se reescribe: se reutiliza.
- Resultado observable (sesión 2): un enlace `aportaya://unirse/<codigo>` entregado por el SO con la app abierta llega a «Invitación al grupo» **también** si llega mientras la app todavía hidrata la sesión (antes de que exista el enrutador), y eso queda probado en Linux con `flutter test`.
- Kill-test: `flutter test test/widget/enlace_en_caliente_test.dart` — el caso «enlace durante la hidratación» en rojo demuestra que NO está hecho.
- IN: `apps/movil/lib/app.dart` (observador del enlace previo al enrutador), `apps/movil/test/widget/enlace_en_caliente_test.dart` (nuevo), este PLAN/REPORTE.
- OUT: `SceneDelegate.swift` (se toma tal cual de #631), Patrol, `ci.yml`, logs del enlace (prohibido loguear el código; la rama NO incluye la instrumentación de #628), timeouts/reintentos/delays.
- Ambigüedades:
  - A3: el pedido dice «PR a dev» y ya existe #631 con el mismo arreglo nativo. Supuesto: este PR **contiene** el commit de #631 y lo amplía; se mergea uno solo (Pablo decide). Confirmar con Pablo.
  - A4: el pedido pide reproducir la causa en Linux. La causa del rojo de CI (cola `QOS_CLASS_BACKGROUND` del engine iOS) es nativa y no corre en `flutter test`. Supuesto: en Linux se reproduce y prueba el **contrato Dart** (`flutter/navigation` → `pushRouteInformation`) que usa el arreglo nativo, en tres niveles (regla 65), más la carrera Dart demostrable (enlace antes del enrutador). La causa nativa queda demostrada por el log de CI de #628, no por Linux.

## H2 — El enlace en caliente llega al enrutador por el contrato real, probado en Linux
**CA:** Dado AportaYa abierto, cuando el SO entrega `pushRouteInformation` por `flutter/navigation` (el mismo mensaje que manda `SceneDelegate`), entonces la app muestra «Invitación al grupo», haya o no terminado de hidratar la sesión.
**DoD:** `flutter test test/widget/enlace_en_caliente_test.dart` verde (salida en `evidencia/`) · `flutter analyze` sin issues nuevos · `flutter test` completo (incluye goldens) exit 0.
**Estado:** HECHO (en Linux; el dispositivo es H3.S1.M2)

### H2.S1 — Reproducción (rojo) y arreglo (verde)
**CA:** el test del enlace durante la hidratación falla en `dev` y pasa con el arreglo; los demás niveles pasan en ambos.
**DoD:** salida literal del rojo y del verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Test del contrato `flutter/navigation` en 3 niveles: correcto (portada → invitación), límite (mismo enlace dos veces; dos enlaces seguidos gana el último; enlace durante la hidratación), inválido (otro esquema / código mal formado no abre la invitación ni rompe) | el caso «durante la hidratación» falla sin arreglo; el resto pasa | `flutter test test/widget/enlace_en_caliente_test.dart` → 1 rojo, salida en `evidencia/10-rojo-sin-arreglo.txt` | HECHO — `+5 -1`, el único rojo es «durante la hidratación»: `Could not find a generator for route … in the _WidgetsAppState` (`evidencia/10`) |
| H2.S1.M2 | Arreglo mínimo en `lib/app.dart`: un observador dado de alta antes que el `MaterialApp` de la apertura guarda el enlace que llega sin enrutador y lo usa como ubicación inicial; con enrutador, lo entrega a su `routeInformationProvider` | el test completo pasa | `flutter test test/widget/enlace_en_caliente_test.dart` → todos verdes, `evidencia/11-verde-con-arreglo.txt` | HECHO — `+6: All tests passed!` (`evidencia/11`) |

### H2.S2 — Regresión
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S2.M1 | `flutter analyze` del paquete | sin issues | `flutter analyze` → `No issues found!` (`evidencia/12-analyze.txt`) | HECHO — `dart format` 0 cambios, `dart analyze --fatal-infos` y `flutter analyze`: `No issues found!` (`evidencia/12`) |
| H2.S2.M2 | `flutter test` completo, incluidos goldens | exit 0 | `flutter test` → `All tests passed!` (`evidencia/13-flutter-test.txt`) | HECHO — suites de CI: `+1337` front, `+294` goldens, `+6` a11y, todas `All tests passed!`. `flutter test` a secas: 1887 rojos, todos en `test/capturas/` (generadores con `--update-goldens`, PNG no versionados; ENVIRONMENT, ajeno) (`evidencia/13`) |

## H3 — Entrega
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | PR (no draft) a `dev` + comentario en #628 enlazándolo | PR abierto y comentario publicado | `gh api repos/.../pulls/<n>` → `draft:false` | HECHO — PR #656 `draft:false`; comentario https://github.com/PabloArauzCaballero/PasanakuBackend/pull/628#issuecomment-7443703839 |
| H3.S1.M2 | Verificación en iPhone real (TestFlight) | Pablo ve la invitación al abrir el enlace con la app en segundo plano, 5/5 | pasos en REPORTE §Pendiente de verificación en dispositivo | A MEDIAS — Qué anda: el arreglo nativo y el observador Dart corrieron en el simulador de CI y los tests de widget lo cubren (REPORTE «No cubierto»). Qué no anda: ninguna prueba en un iPhone real. Qué falta exactamente: abrir el enlace de invitación con la app en segundo plano, 5 de 5, con el build de TestFlight (pasos en REPORTE «Pasos exactos para Pablo»). Dónde quedó: código en `dev`, compila; falta solo la corrida en TEST/dispositivo (Mac de Pablo). · **2026-12-10 (dec8 lote4):** verificación en iPhone real con TestFlight: acción en persona de Pablo, no cerrable aquí. Sigue A MEDIAS |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin macOS local: solo CI reproduce | ~25 min por corrida | rerun solo del job; variante que repite el enlace |
| El intermitente no se reproduce en N corridas | causa sin demostrar | declarar A MEDIAS con lo observado, sin arreglo a ciegas |
| El log del código de invitación filtra el secreto | fuga | recortar a esquema+host en nativo y Dart; códigos del test son sintéticos |
