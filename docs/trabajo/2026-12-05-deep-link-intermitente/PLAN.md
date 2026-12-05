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
**Estado:** HECHO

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
| H1.S2.M2 | Arreglo (producto o test) sin timeouts/reintentos/skip | `02` pasa | `flutter analyze` + `flutter test` exit 0 (en CI `frontend`) | HECHO — `SceneDelegate.swift` (PR #631, head `0fa803e`); Frontend job 145726244357 `success` (`dart analyze --fatal-infos` + `flutter test`); test 02 en 2–3 s |
| H1.S2.M3 | Retirar instrumentación de diagnóstico del arreglo | diff del arreglo sin la variante ni el recorte de CI | `git diff origin/dev --stat` | HECHO — rama `claude/celular-deep-link-en-caliente`: solo `ios/Runner/SceneDelegate.swift` (+29) y `docs/trabajo/…`; sin `_soporte.dart`, sin test 03, sin `ci.yml` |
| H1.S2.M4 | 5 corridas verdes de `Release iOS` sobre el head del arreglo | 5/5 PASS | run ids pegados | HECHO — 5/5 `success` sobre `0fa803e`: jobs 145736638715, 145748901009, 145759758923, 145771916903, 145780673714 (`evidencia/04`) |
| H1.S2.M5 | PR del arreglo (no draft) + cerrar PR draft + REPORTE.md | PR abierto, draft cerrado | `gh api repos/.../pulls/<n>` | HECHO — PR #631 abierto (no draft); #628 cerrado sin mergear; REPORTE.md escrito |
| H1.S2.M6 | (agregada 2026-12-05, descubierta en el camino) Arreglo + instrumentación en la rama de diagnóstico: el enlace llega rápido aunque la cola BACKGROUND siga demorada | `03 diag` 5/5 ok y `dart didPushRouteInformation` a ≤1 s del nativo mientras `cola BACKGROUND corrio a +N ms` es grande | grep `enlace-diag` del job | HECHO — job 145735520973: 3/3, 03 diag 5/5; Dart a 2–105 ms del nativo con BACKGROUND hasta +4464 ms (`evidencia/03`) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin macOS local: solo CI reproduce | ~25 min por corrida | rerun solo del job; variante que repite el enlace |
| El intermitente no se reproduce en N corridas | causa sin demostrar | declarar A MEDIAS con lo observado, sin arreglo a ciegas |
| El log del código de invitación filtra el secreto | fuga | recortar a esquema+host en nativo y Dart; códigos del test son sintéticos |
