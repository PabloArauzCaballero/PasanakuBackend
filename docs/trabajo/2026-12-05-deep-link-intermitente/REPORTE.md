# Reporte — Deep link intermitente con la app abierta (iOS «en caliente»)

> **AVANCE: 13 / 16 — 81,2 %.**

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md)
- Rama(s): `claude/celular-deep-link-intermitente` (PR #628, draft, diagnóstico, NO MERGEAR) · `claude/celular-deep-link-en-caliente` (PR #631, arreglo nativo) · `claude/celular-deep-link-arreglo` (esta sesión: arreglo nativo de #631 + arreglo Dart + test en Linux)
- Peldaño de evidencia alcanzado:
  - Dart (`lib/app.dart`, test nuevo): `TESTED` en Linux (rojo antes → verde después, regresión front/goldens/a11y en verde).
  - Nativo iOS (`SceneDelegate.swift`): `TESTED` en el simulador de CI, 1 de 5 corridas pedidas.
  - Dispositivo real: **pendiente de verificación en dispositivo (TestFlight)**. No hay iPhone en este entorno.
  - Peldaño del trabajo (el más bajo): `TESTED`. No está cerrado.

## Causa raíz

Hay **dos** caminos por los que un enlace `aportaya://unirse/<codigo>` con la app abierta no llega a «Invitación al grupo». Son independientes y este PR arregla los dos.

**1. Nativo iOS. Es la causa del rojo intermitente de `deep_link_test 02` en CI (demostrada en #628).**
Flutter 3.44.8, `FlutterEngine.sendDeepLinkToFramework` (`FlutterEngine.mm:1606`), espera el primer cuadro en `dispatch_get_global_queue(QOS_CLASS_BACKGROUND, 0)` (`FlutterEngine.mm:1512`) antes de mandar `pushRouteInformation`. Con el equipo cargado, esa cola corrió entre 13 y 23 s tarde. Mientras tanto, Dart y el hilo principal respondían en 1–2 ms (`evidencia/02`, job 145716116052):
```text
15:25:52.216 [enlace-diag] nativo escena openURLContexts aportaya://unirse
15:25:52.218 [enlace-diag] nativo cola USER_INITIATED corrio a +1 ms
15:25:52.219 [enlace-diag] dart ping nativo recibido: ping
15:26:02.287 [enlace-diag] test iteracion 0:FALLA
15:26:14.891 [enlace-diag] nativo cola BACKGROUND corrio a +22674 ms
15:26:15.589 [enlace-diag] dart didPushRouteInformation aportaya://unirse
```
Clasificación 80.4: `PRODUCT_BUG`. Arreglo (de #631, tomado sin cambios por cherry-pick): cuando la vista Flutter ya está pintando, `SceneDelegate` manda el mismo `pushRouteInformation` por `engine.navigationChannel`, sin pasar por esa cola. Con el arreglo y la cola BACKGROUND todavía demorada (+387…+4464 ms), el enlace llegó a Dart en 2–100 ms en 5 de 5 intentos (`evidencia/03`).

**2. Dart. Es la carrera «enlace antes de que el enrutador exista». Se reproduce en Linux.**
`AppAportaYa` crea el `GoRouter` recién después de hidratar la sesión (`lib/app.dart`, `_hidratarSesion`). Hasta entonces muestra la apertura de marca en un `MaterialApp` sin rutas. Ese `WidgetsApp` es un observador del binding y toma el enlace como ruta con nombre. Ahí falla y el enlace se pierde:
```text
FlutterError: Could not find a generator for route RouteSettings("/<código sintético>", null) in the _WidgetsAppState.
```
El arreglo nativo lo vuelve más probable, no menos: `isDisplayingFlutterUI` ya es verdadero con la apertura de marca, así que el enlace sale al instante, quizás antes de que termine la hidratación. Antes, la demora de la cola BACKGROUND a veces lo «salvaba». Clasificación 80.4: `PRODUCT_BUG`. Arreglo: `_AppAportaYaState` se da de alta como `WidgetsBindingObserver` en `initState`, antes que cualquier `MaterialApp`. Sin enrutador, guarda el enlace en memoria y lo usa como `initialLocation`. Con enrutador, lo entrega con `go`. No hay plazos, reintentos ni esperas fijas.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M4 | Instrumentación nativa y Dart. Hay falla y éxito instrumentados (sesión 1, #628) | `gh api …/jobs/<id>/logs \| grep enlace-diag` | PASS — `evidencia/01`, `evidencia/02` |
| H1.S2.M1 | Causa nativa enunciada y clasificada | extracto del log | PASS — §Causa raíz 1, `evidencia/02` |
| H1.S2.M2 | `deep_link_test 02` pasa con el arreglo nativo | `gh api …/jobs/145780673714/logs` | PASS (1 corrida) — `evidencia/04` |
| H1.S2.M3 | Arreglo sin la instrumentación de #628 (sin `_soporte.dart` de diag, sin test 03, sin `ci.yml`, sin logs del enlace) | `git diff origin/dev --stat` | PASS — §Evidencia |
| H1.S2.M6 | El enlace llega rápido aunque la cola BACKGROUND siga demorada | grep `enlace-diag` del job 145735520973 | PASS — `evidencia/03` |
| H2.S1.M1 | Test del contrato `flutter/navigation` en 3 niveles. Rojo en el caso de la hidratación | `flutter test test/widget/enlace_en_caliente_test.dart` | PASS (rojo esperado `+5 -1`) — `evidencia/10` |
| H2.S1.M2 | Arreglo Dart: el test completo en verde | mismo comando | PASS `+6: All tests passed!` — `evidencia/11` |
| H2.S2.M1 | Formato y análisis sin issues | `dart format --set-exit-if-changed`, `dart analyze --fatal-infos`, `flutter analyze` | PASS — `evidencia/12` |
| H2.S2.M2 | Suites de CI en verde, incluidos goldens | `flutter test <front>` / `test/goldens` / `test/a11y` | PASS `+1337` / `+294` / `+6` — `evidencia/13` |
| H3.S1.M1 | PR #656 (no draft) a `dev` y comentario en #628 | `gh api repos/pabloarauzcaballero/pasanakubackend/pulls/656 --jq .draft` | PASS `false` · comentario `#issuecomment-7443703839` |

## A medias
### H1.S2.M5 — PR del arreglo + cerrar el draft
- Qué anda: hay dos PR abiertos no draft con el mismo arreglo nativo: #631 y #656 (esta rama), que además trae el arreglo Dart y el test.
- Qué no anda: #628 sigue abierto. Esta sesión tenía orden de comentar en #628, no de cerrarlo.
- Qué falta exactamente: Pablo elige qué PR mergea (A3). Después se cierran #628 y el PR que sobre.
- Dónde quedó: ramas en `origin`. Compilan. Sin cambios locales pendientes.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S2.M4 | TODO (1/5) | Relanzar `Release iOS (macOS)` 4 veces sobre el head del PR elegido y pegar los run ids. Depende de la elección de A3 |
| H3.S1.M2 | TODO — **pendiente de verificación en dispositivo (TestFlight)** | Pablo, con los pasos de abajo |

### Pasos exactos para Pablo (iPhone, build de TestFlight con este PR)
1. Instalá desde TestFlight la build generada desde el head de este PR (o del que se mergee).
2. Abrí AportaYa y quedate en la portada («Crear mi cuenta» visible). Mandala a segundo plano con el gesto de inicio, sin cerrarla.
3. Desde Notas (o Mensajes contigo mismo), tocá un enlace de invitación **de prueba** `aportaya://unirse/<código de una invitación de TEST>`. No uses una invitación de un grupo real: el código lleva un secreto.
4. Esperado: la app vuelve al frente y en menos de 1 s muestra «Invitación al grupo» con el botón «Ingresar», sin reiniciarse ni volver a la apertura de marca.
5. Volvé a la portada y repetí los pasos 2–4 cinco veces. Las cinco tienen que llegar.
6. Variante de la carrera Dart: cerrá la app del todo (deslizar en el selector). Abrila y, **mientras se ve la apertura de marca**, volvé a Notas y tocá el enlace. Esperado: termina en «Invitación al grupo», no en la portada.
7. Si alguna falla, anotá cuál paso, la hora y si la app venía de segundo plano o recién abierta. No mandes el enlace ni capturas que lo muestren.

## Evidencia
- `evidencia/00`–`02`: fallas previas y diagnóstico instrumentado (sesión 1, #628).
- `evidencia/03`: arreglo nativo con marcas (rama de diagnóstico), 5/5.
- `evidencia/04`: `Release iOS` del head de #631, `deep_link_test 02 … PASSED`.
- `evidencia/10`, `11`: rojo → verde del test Dart.
- `evidencia/12`, `13`: análisis y suites.

```text
$ flutter test test/widget/enlace_en_caliente_test.dart        # sin el arreglo Dart
00:01 +3: límite el enlace que llega mientras se hidrata la sesión (sin enrutador todavía) abre la invitación al terminar
Actual: FlutterError:<Could not find a generator for route RouteSettings("/<sintético>", null) in the _WidgetsAppState.
00:02 +5 -1: Some tests failed.
$ flutter test test/widget/enlace_en_caliente_test.dart        # con el arreglo
00:02 +6: All tests passed!
$ dart analyze --fatal-infos
No issues found!
$ flutter test test/unidad test/widget test/contrato test/identidad test/pasanaku test/billetera test/navegacion test/alianzas --timeout 60s
03:21 +1337: All tests passed!
$ flutter test test/goldens --timeout 60s
00:50 +294: All tests passed!
$ flutter test test/a11y --timeout 60s
00:02 +6: All tests passed!
$ git diff origin/dev --stat -- apps .github
 apps/movil/ios/Runner/SceneDelegate.swift              | 29 +++++
 apps/movil/lib/app.dart                                | 34 ++++-
 apps/movil/test/widget/enlace_en_caliente_test.dart    | 175 +++++ (nuevo)
```

## No cubierto
- **Ninguna prueba en un iPhone real.** El arreglo nativo corrió solo en el simulador de CI, y 1 de las 5 corridas pedidas.
- El arreglo Dart **no corrió en iOS**: lo cubre `flutter test` en Linux. Su primera corrida en el simulador es el CI de este PR.
- La causa nativa (cola `QOS_CLASS_BACKGROUND`) **no se reproduce en Linux**: `flutter test` no tiene engine iOS. Lo que se ejercita en Linux es el contrato Dart que usa el arreglo (`flutter/navigation` → `pushRouteInformation`), contra la app real y no contra un doble.
- Android (App Links y el esquema propio en caliente): sin ejercitar en esta sesión. El observador nuevo también atiende los enlaces de Android, porque es la misma API del binding. Lo cubren los tests de widget, no un dispositivo.
- `flutter test` a secas sale en rojo por `test/capturas/` (1887). Son generadores de capturas que necesitan `--update-goldens` y PNG que el repo no versiona. Se clasifican `ENVIRONMENT` y son ajenos a este cambio (`evidencia/13`).

## Desvíos del plan
- No se partió de cero: ya existía el PR #631 con el arreglo nativo. Se lo tomó por cherry-pick (`0fa803e50` → `ff2ed703d`) para no reescribirlo ni duplicarlo. Esta rama agrega lo que #631 no tenía: test reproducible en Linux y arreglo de la carrera Dart.
- El PLAN y el REPORTE comparten carpeta con la sesión 1 (`2026-12-05-deep-link-intermitente`), como pedía la tarea. Si se mergea este PR, #631 queda en conflicto en estos dos archivos y se cierra.
- Para compilar en Linux hubo que generar tokens y clientes OpenAPI/Dart (`./gradlew generateOpenApiClients`, `scripts/generar-clientes.sh`), igual que CI. Los archivos generados que cambiaron (`clientes/dart/*`) y `gradlew.bat` (fin de línea) **no** se commitearon.

- El candado `blocker_gate.py` frenó el cierre dos veces por `H9.S1.M5 [BLOQUEADO]` de `docs/trabajo/2026-12-04-corr-b-alta/PLAN.md`. Es de otro trabajo y no se tocó: está fuera del alcance de este trabajo (regla 00 §3) y la tarea programada prohíbe hacer cambios ajenos aunque los pida un hook de cierre. Lo tiene que resolver el dueño de ese trabajo.

## Riesgos residuales
- `didPushRouteInformation` de `AppAportaYa` ahora toma **todos** los enlaces del SO y los entrega con `GoRouter.go`, en vez de dejarlos al observador del `GoRouteInformationProvider`. El efecto es el mismo (`NavigatingType.go`, mismo `redirect`), y 1337 tests de widget y los 6 del enlace lo confirman. Pero si una versión futura de go_router cambia cómo trata un enlace del SO, este camino no se va a enterar.
- Antes del arreglo Dart, el `FlutterError` del enlace perdido llevaba el código de invitación (con el secreto) dentro de `RouteSettings`. Hoy no hay monitoreo de errores en `apps/movil/lib`: no se encontró `FlutterError.onError`, sentry ni crashlytics. Así que no salió del dispositivo. Con el arreglo ese error ya no se produce.
- Las 5 corridas de `Release iOS` siguen sin hacerse (1/5).

## Decisiones y ambigüedades
- **A3** — Ya existe #631 con el mismo arreglo nativo y el pedido decía «PR a dev». Supuesto: este PR lo **contiene** y lo amplía. Se mergea uno solo. **Confirmar con Pablo.**
- **A4** — Reproducir «la causa» en Linux. La causa del rojo de CI es nativa. Supuesto: en Linux se demuestra la carrera Dart, que también pierde el enlace, y se prueba el contrato que usa el arreglo nativo. La causa nativa queda demostrada por el log de CI de #628. **Confirmar con Pablo** que esto alcanza.
- A1 y A2 (sesión 1) siguen abiertas, sin cambios.
