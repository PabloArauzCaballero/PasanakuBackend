# Reporte — Causa raíz del intermitente `deep_link_test 02` (Release iOS)

> **AVANCE: 10 / 10 — 100,0 %.**

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md)
- Rama(s): `claude/celular-deep-link-en-caliente` (arreglo, PR #631 a `dev`, no draft) · `claude/celular-deep-link-intermitente` (diagnóstico, PR draft #628, cerrado sin mergear)
- Peldaño de evidencia alcanzado: `REGRESSION_VERIFIED` para el camino cambiado: test dirigido 02 en 5/5 sobre el mismo head, y en esas mismas corridas los jobs de regresión de la app en verde (Frontend analyze + test, navegación en simulador iOS, goldens). Lo que queda sin verificar está en «No cubierto»; la decisión A1 sigue a confirmar.
- Clasificación del fallo (regla 80.4): **PRODUCT_BUG**

## Causa raíz

**Enunciado.** Con la app abierta, Flutter 3.44.8 no entrega a Dart en el acto un enlace `aportaya://` que llega por `scene:openURLContexts:`. `FlutterSceneLifeCycle.mm:289-318` → `handleDeeplink` → `FlutterEngine.sendDeepLinkToFramework` (`FlutterEngine.mm:1606`) primero llama a `waitForFirstFrame:3.0`. Esa espera corre en `dispatch_get_global_queue(QOS_CLASS_BACKGROUND, 0)` (`FlutterEngine.mm:1512`), y recién después se manda `pushRouteInformation` por `navigationChannel`. La cola BACKGROUND es la de menor prioridad del sistema. Con el simulador de CI cargado, el bloque tardó entre 1,3 y **22,7 s** en correr, aunque el primer cuadro ya estaba pintado y la espera en sí era instantánea. El test espera 10 s, así que falla con «en el árbol: 0 · ruta: /portada».

**Por qué es de producto y no del test.** Una persona con la app abierta y el teléfono cargado (o en modo de ahorro de energía, que restringe esa cola) ve la invitación muchos segundos después. Si abre dos enlaces seguidos, pueden llegar **desordenados**: en la falla instrumentada, los enlaces 0 y 1 entraron al enrutador después del 2, y la app terminó en una invitación vieja.

**Cómo se demostró.** Experimento discriminante en el mismo instante en que llega la URL: (a) un bloque en la cola BACKGROUND; (b) un bloque en USER_INITIATED; (c) un ping directo a Dart por un canal propio. Si el retraso estuviera en Dart o en el hilo principal, (c) también llegaría tarde.

Falla instrumentada — job 145716116052, test `03 diag`, proceso 49297 (literal, recortado; completo en `evidencia/02-falla-instrumentada-145716116052.txt`):

```text
15:25:52.216 [enlace-diag] nativo escena openURLContexts aportaya://unirse
15:25:52.218 [enlace-diag] nativo cola USER_INITIATED corrio a +1 ms
15:25:52.219 flutter: [enlace-diag] dart ping nativo recibido: ping
15:26:02.287 flutter: [enlace-diag] test iteracion 0:FALLA
15:26:12.483 flutter: [enlace-diag] test iteracion 1:FALLA
15:26:14.891 [enlace-diag] nativo cola BACKGROUND corrio a +22674 ms
15:26:15.587 [enlace-diag] nativo main tras BACKGROUND a +23370 ms
15:26:15.589 flutter: [enlace-diag] dart didPushRouteInformation aportaya://unirse
15:26:15.588 [enlace-diag] nativo cola BACKGROUND corrio a +13201 ms
15:26:15.718 flutter: [enlace-diag] dart didPushRouteInformation aportaya://unirse
```

El ping llega en 3 ms; `pushRouteInformation` llega 2 ms después de que sale el bloque BACKGROUND. Una sola causa explica todos los síntomas del log original (job 145647598410):

| Síntoma | Explicación |
|---|---|
| `UIOpenURLAction` recibido, sin `Enlace recibido por el enrutador` en 10 s | El mensaje sigue encolado detrás del bloque BACKGROUND |
| `en el árbol: 0 · tocables: 0 · ruta: /portada` | El enrutador todavía no recibió nada |
| Sin `Failed to handle route information` ni `Timeout waiting for first frame` | No hubo error: el mensaje llegó tarde |
| ~3 de 5 corridas | Depende de la carga del simulador en ese momento |
| El test 01 pasa siempre | No usa el SO: la URI entra por `GoRouter.initialLocation` |
| `ciclo de vida: null` | No está relacionado: en los procesos del test 02 nunca llega un estado de ciclo de vida a Dart, ni siquiera en verde (ver «No cubierto») |

Hipótesis descartadas, con evidencia:

| H | Hipótesis | Resultado |
|---|---|---|
| Ha | El engine no la reenvía (no está en la escena / un plugin la consume) | **Falsa**: `raiz=flutter engine=ok mismaEscena=si` y siempre termina llegando a Dart |
| Hb | Llega antes de que el Router registre su observer | **Falsa**: el observer ya existe (portada visible) y el ping llega al instante |
| Hc | La consume el GoRouter del test 01 | **Falsa**: Patrol relanza la app por test (pid 45117 vs 45251 en el log original) |
| Hd | `FlutterDeepLinkingEnabled` / escena | **Falsa**: la clave no está en Info.plist ⇒ YES (`FlutterSharedApplication.mm:60`); el enlace llega |
| He | Carrera con «Wait for app to idle» de XCUI | **Falsa**: el nativo la recibe a los 3 ms del `UIOpenURLAction` |
| Hf | Otro observer la consume antes del provider | **Falsa**: `dart didPushRouteInformation` y `Enlace recibido` siempre van juntos (≤8 ms) |
| **Hg** | **La cola QOS_CLASS_BACKGROUND de `waitForFirstFrame` demora la entrega** | **Demostrada** (bloque de arriba) |

## Arreglo

`apps/movil/ios/Runner/SceneDelegate.swift` (+29 líneas, único archivo de código del PR #631). Si llega un enlace `aportaya://` y el `FlutterViewController` raíz ya está pintando (`isDisplayingFlutterUI`, `FlutterViewController.h:198`), manda el mismo `pushRouteInformation` con `{"location": url.absoluteString}` por `engine.navigationChannel` (`FlutterEngine.h:345`). Es el mismo mensaje y el mismo canal que usa el engine, pero sin pasar por la cola BACKGROUND. Los otros esquemas, y el caso en que Flutter todavía no pinta, siguen el camino de Flutter (`super`).

No se tocó el test, el plazo, los reintentos ni las aserciones (regla 80.5). La instrumentación de diagnóstico **no** está en el arreglo: el observer Dart, el ping, el test 03 y el volcado en `ci.yml` quedaron solo en #628.

Arreglo + marcas en la rama de diagnóstico — job 145735520973 (literal, recortado; completo en `evidencia/03-arreglo-con-marcas-145735520973.txt`):

```text
16:29:46.046 [enlace-diag] nativo escena openURLContexts aportaya://unirse
16:29:46.124 [enlace-diag] nativo ARREGLO: pushRouteInformation directo
16:29:46.151 flutter: [enlace-diag] dart didPushRouteInformation aportaya://unirse
16:29:46.506 [enlace-diag] nativo cola BACKGROUND corrio a +387 ms
16:29:48.305 [enlace-diag] nativo main tras BACKGROUND a +2186 ms
16:29:51.434 [enlace-diag] nativo main tras BACKGROUND a +4464 ms
✅ Successful: 3   ❌ Failed: 0     (03 diag: 5/5 ok, 526–759 ms)
```

Con el arreglo, el enlace llega a Dart entre 2 y 105 ms después del nativo, mientras la cola BACKGROUND sigue tardando hasta 4,5 s.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Log nativo al recibir la URL (esquema + host) | `gh api …/jobs/145687518457/logs \| grep enlace-diag` | PASS — `evidencia/01` |
| H1.S1.M2 | Log Dart en `didPushRouteInformation` | mismo grep | PASS — `evidencia/01`, `evidencia/02` |
| H1.S1.M3 | Test 03 repetitivo + volcado también en verde | grep en job verde 145687518457 | PASS — `evidencia/01` |
| H1.S1.M4 | ≥1 éxito y ≥1 falla instrumentados | runs 47520892313 (éxito) y 47530948793 (falla) | PASS |
| H1.S2.M1 | Causa enunciada y clasificada | ver «Causa raíz» | PASS — PRODUCT_BUG |
| H1.S2.M3 | Arreglo sin instrumentación | `git diff origin/dev --stat` en la rama del arreglo | PASS — solo `SceneDelegate.swift` + `docs/` |
| H1.S2.M6 | Arreglo con marcas: entrega rápida con BACKGROUND demorada | job 145735520973 | PASS — `evidencia/03` |
| H1.S2.M2 | Arreglo de producto en `SceneDelegate.swift`, sin tocar el test | Frontend job 145726244357 + Release iOS | PASS — test 02 en 2–3 s |
| H1.S2.M4 | Release iOS 5/5 sobre el head del arreglo `0fa803e` | `gh api …/actions/jobs/<id>` ×5 | PASS — `evidencia/04` |
| H1.S2.M5 | PR #631 (no draft) abierto; #628 cerrado sin mergear; este reporte | `gh api repos/…/pulls/628` → `closed merged=false` | PASS |

## A medias
ninguna

## Pendiente
ninguna. El merge del PR #631 queda a cargo del dueño del repo: no se mergea por instrucción.

## Evidencia

- `evidencia/00-fallas-previas.txt` — misma firma en los jobs 145555302605, 145599749027 y 145647598410.
- `evidencia/01-exito-instrumentado-145687518457.txt` — éxito instrumentado: el nativo recibe y Dart llega 6,2 s después (test 02) y 2,8 s después (test 03, iteración 0).
- `evidencia/02-falla-instrumentada-145716116052.txt` — falla instrumentada, experimento discriminante.
- `evidencia/03-arreglo-con-marcas-145735520973.txt` — arreglo con marcas, corrido en la rama de #628.
- Frontend del arreglo (`dart analyze --fatal-infos` + `flutter test`), run 47536650197, job 145726244357: `success`.
- Release iOS sobre el head del arreglo `0fa803e`:

| # | Job | Intento del run 47536650197 | Head | Resultado | Test 02 |
|---|---|---|---|---|---|
| 1 | 145736638715 | 1 | `0fa803e` | success | ✅ (2s) |
| 2 | 145748901009 | 2 | `0fa803e` | success | ✅ (3s) |
| 3 | 145759758923 | 3 | `0fa803e` | success | ✅ (3s) |
| 4 | 145771916903 | 4 | `0fa803e` | success | ✅ (2s) |
| 5 | 145780673714 | 5 | `0fa803e` | success | ✅ (2s) |

```text
$ gh api repos/PabloArauzCaballero/PasanakuBackend/actions/jobs/145780673714 --jq '"\(.id) intento=\(.run_attempt) head=\(.head_sha[0:7]) \(.conclusion) \(.completed_at)"'
145780673714 intento=5 head=0fa803e success 2026-12-05T19:03:16Z
✅ 01 URI de inicio abre la pantalla de unirse (integration_test/deep_link_test.dart) (2s)
✅ 02 deep link con la app abierta navega sin reiniciar (integration_test/deep_link_test.dart) (2s)
✅ Successful: 2
❌ Failed: 0
```
Salida literal de las cinco en `evidencia/04-cinco-corridas-arreglo-0fa803e.txt`.

## No cubierto

- **Arranque en frío** (`scene:willConnectToSession:` → `handleDeeplink`): sigue el camino de Flutter con la misma espera en la cola BACKGROUND. Ahí la espera del primer cuadro tiene sentido. El test 01 no lo ejercita (usa `initialLocation`). Sin verificar.
- **Enlace con la app abierta pero antes del primer cuadro**: va por `super` y conserva la demora. Sin verificar.
- **Enlace durante la hidratación de sesión**: `AppAportaYa` muestra un `MaterialApp` sin router. Su `_WidgetsAppState.didPushRouteInformation` consumiría el enlace, y se perdería al crearse el router. Es un caso de producto anterior a este cambio; no lo reproduje ni lo toqué.
- **Plugins de escena**: para `aportaya://` con la vista pintando ya no se llama a `super`, así que los plugins con `FlutterSceneLifeCycleDelegate` no ven ese URL. Hoy ningún plugin de la app atiende ese esquema (revisé `pubspec.yaml`), pero no lo verifiqué en runtime.
- **Dispositivo físico** y modo de ahorro de energía: solo se probó en el simulador de CI.
- **`ciclo de vida: null`** en los procesos de los tests 02 y 03: con UIScene, Dart no recibe ningún estado de ciclo de vida en esos arranques (en el del test 01 sí: `resumed`). No afecta a este bug, pero `AppLifecycleListener` en `lib/app.dart` (candado de sesión) depende de esos estados. Lo dejo como hallazgo aparte, sin investigar.
- `flutter analyze` / `flutter test` locales: no se pudieron correr; la evidencia es del CI (Frontend). El bootstrap local necesita `repo.yarnpkg.com`, que el proxy de la sesión rechaza con 403.

## Desvíos del plan

- Sin log en `AppDelegate`: con UIScene, UIKit entrega la URL a la escena (`FlutterSceneLifeCycle.mm:446-449`), así que `application:openURL:` no participa.
- Se agregó H1.S2.M6 (arreglo con marcas en la rama de diagnóstico) para mostrar que la entrega es rápida aunque la cola BACKGROUND siga demorada.
- Corridas de CI perdidas por errores míos en la rama de diagnóstico: un `unnecessary_import` (`--fatal-infos`), un `override` faltante en Swift y el tipo de retorno del handler del ping. Cada uno costó una vuelta de CI.
- Las 5 corridas son reruns del mismo job sobre el head del arreglo `0fa803e`. Este reporte y su plan se suben después, en un commit solo de `docs/`, que vuelve a correr el CI.

## Riesgos residuales

- La demora vive en el engine de Flutter; el arreglo la evita solo para `aportaya://` con la vista pintando. Si se agregan enlaces universales (`https`, `scene:continueUserActivity:`), pasan por el mismo `handleDeeplink` con la misma demora. Habría que extender el arreglo.
- Si una versión futura de Flutter cambia el contrato de `pushRouteInformation` (argumentos `location`/`state`), el atajo queda desalineado. Mitigación: al subir Flutter, comparar con `FlutterEngine.sendDeepLinkToFramework`.
- Sin issue abierto aguas arriba en flutter/flutter. Se recomienda reportar `waitForFirstFrame` en `QOS_CLASS_BACKGROUND`.
- Hallazgo aparte, fuera de alcance: `CU10ServidorRealTest` de `nucleo-financiero` falló una vez en el PR #628 (`HTTP/1.1 header parser received no bytes`). Comentado en el PR.

## Decisiones y ambigüedades

- A1 — «5 corridas seguidas»: se tomaron como 5 ejecuciones del job `Release iOS (macOS)` (rerun del job) sobre el mismo head del arreglo. A confirmar con el dueño del repo.
- A2 — La rama de diagnóstico tocó `ci.yml` (volcado del log siempre). Solo ahí, nunca en el arreglo.
- D1 — El arreglo va en `SceneDelegate` (producto) y no en el test, porque la demora afecta a una persona real. Se eligió reusar el canal y el mensaje del engine en vez de un canal propio, para no duplicar el contrato de navegación.
- D2 — Sin log permanente del enlace: el `registrarEnlaceRecibido` de `lib/dominio/diagnostico_api.dart` ya existe (debug, esquema y host) y alcanza.
