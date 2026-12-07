# Plan — Móvil: push real con Firebase Cloud Messaging (archivos de configuración fuera de git)

- Fecha: 2026-12-06 · Repos: PasanakuBackend (`apps/movil`, `.gitignore`, `.github/workflows`) · Rama: `claude/movil-firebase-push` desde `origin/dev` (7f067aba0) · Predecesor: hueco declarado en `apps/movil/lib/infraestructura/android/avisos_push_android.dart`
- Resultado observable: la app de AportaYa, compilada en una máquina que tiene `google-services.json` / `GoogleService-Info.plist`, inicializa Firebase, pide permiso de notificaciones, obtiene el token FCM y abre la pantalla correcta al tocar un aviso; compilada **sin** esos archivos (CI sin secreto, otro dev) compila igual y degrada a «sin push» (la bandeja sigue siendo la fuente de verdad, ADR-035).
- Kill-test: `flutter build apk --debug` con `android/app/google-services.json` movido fuera del repo termina con código ≠ 0, o `git log --all --name-only | grep -E 'google-services.json|GoogleService-Info'` devuelve algo.
- Decisión de Pablo (registrada por el orquestador): los archivos de Firebase **nunca** entran a git; viven en la Mac (builds locales y TestFlight) y como secretos de GitHub para CI.

## Descubrimiento (hechos, con ruta)

- `apps/movil/pubspec.yaml`: sin dependencias de Firebase; SDK `^3.12.2`. Toolchain local: Flutter 3.44.8 / Dart 3.12.2.
- Puerto `apps/movil/lib/dominio/puertos/avisos_push.dart` (`AvisosPush`: `token()`, `toques`). Adaptadores: `infraestructura/android/avisos_push_android.dart` (MethodChannel sin receptor nativo) e `infraestructura/ios/avisos_push_ios.dart` (devuelve `null`). Resolución en `infraestructura/plataforma.dart:69`. Consumo: `pantallas/soporte/capa_de_apertura.dart:35` (solo `toques`, vía `navegacion/abridor_de_avisos.dart` → `rutaDelAviso`). **Nadie llama `token()` hoy.**
- `infraestructura/capacidades.dart`: Android `soportado` (con nota de hueco), iOS `noSoportado`. Test: `test/unidad/capacidades_test.dart`.
- **No existe endpoint para registrar el token del dispositivo.** `servicios/notificaciones/src/main/resources/openapi/notificaciones.yaml` solo expone `/notificaciones`, webhooks, proveedores, plantillas, envíos, supresión y avisos internos; ningún otro OpenAPI de `servicios/*/src/main/resources/openapi/` lo tiene (búsqueda `dispositivo|fcm|token.*push`). El cliente generado `clientes/dart/notificaciones` sale de ese OpenAPI (`.gitignore:51` ignora el código generado), así que tampoco lo tiene. El PR #642 (rama `claude/mkt-ola3-L2-tiempo-real`, abierto) agrega el emisor (`ProveedorDePush.entregar(tokenDispositivo, …)`) pero tampoco publica un endpoint de alta de token.
- Payload del emisor en el PR #642: `data.ruta` (`EnrutadorDePush.java:52`: `Map.of("envioId", …, "ruta", "/conversaciones")`). Se usa la clave `ruta` para el toque.
- Android: Kotlin DSL, `settings.gradle.kts` declara plugins con `apply false`; AGP 9.0.1; `app/build.gradle.kts` sin plugin de Kotlin explícito. `MainActivity.kt` declara el hueco de Firebase.
- iOS: CocoaPods (`Podfile`, `Podfile.lock` versionado), plataforma 15.5, sin `.entitlements`, sin `UIBackgroundModes`.
- CI: `apk-de-prueba.yml` (APK release contra TEST) y `ci.yml` job `release-ios` (`flutter build ipa`).
- Versiones verificadas en pub.dev (API `pub.dev/api/packages/<p>`, 2026-12-06): `firebase_core 5.2.0` y `firebase_messaging 17.1.0`, ambos `sdk ^3.12.0`, `flutter >=3.44.0` → compatibles con 3.44.8/3.12.2.
- Plugin de Gradle verificado en la doc oficial (`firebase.google.com/docs/android/setup`): `id("com.google.gms.google-services") version "4.6.0"`; `4.6.0` es también el último en `dl.google.com/.../google-services/maven-metadata.xml`.
- Skills leídas (AGENTS.md): `flutter-development`, `flutter-testing`, `native-code-patterns`, `mobile-release-security`.

## Justificación de dependencias (regla 90.4.2)

| Dependencia | Qué resuelve | Mantenimiento / licencia | Superficie que abre |
|---|---|---|---|
| `firebase_core ^5.2.0` | Inicializa el SDK nativo con la config de plataforma | FlutterFire (Google), BSD-3 | SDK nativo de Firebase en Android/iOS |
| `firebase_messaging ^17.1.0` | Token FCM, refresco, permiso, toque del aviso | FlutterFire (Google), BSD-3 | Recepción de mensajes FCM; el contenido se trata como no confiable (`rutaDelAviso`) |
| `com.google.gms.google-services 4.6.0` (Gradle) | Convierte `google-services.json` en recursos | Google | Solo en build; se aplica **solo si el archivo existe** |

No había equivalente previo: el puerto ya pedía FCM/APNs (ADR-035) y el hueco lo declaraba.

## Alcance

- IN: `.gitignore`; `apps/movil/pubspec.yaml`, `pubspec.lock`; `apps/movil/android/settings.gradle.kts`, `android/app/build.gradle.kts`, `AndroidManifest.xml` si hace falta, `MainActivity.kt` (comentario del hueco); `apps/movil/ios/Runner.xcodeproj/project.pbxproj`, `ios/Runner/Runner.entitlements`, `ios/Runner/Info.plist`, `ios/Podfile.lock`; `apps/movil/lib/dominio/puertos/` (puerto nuevo de registro), `lib/infraestructura/` (adaptador Firebase, plataforma, capacidades), `lib/proveedores/avisos_push.dart`, `lib/pantallas/soporte/capa_de_apertura.dart`; tests en `apps/movil/test/unidad/`; `.github/workflows/apk-de-prueba.yml` y `ci.yml` (paso opcional); secretos de GitHub; esta carpeta de trabajo.
- OUT: emisor de push del backend (`servicios/notificaciones`, PR #642); Kong; el endpoint de alta de token (no existe: es del backend); goldens (no se regeneran en Mac); `.gitleaksignore`; cualquier otra app.
- Ambigüedades registradas:
  1. **Endpoint de alta del token**: no existe. Supuesto: se aísla detrás de un puerto `RegistroDeDispositivo` con resultado `registrado | rechazado | fallaTransitoria | sinEndpoint`; la implementación de producción es `RegistroDeDispositivoSinEndpoint` (no llama a la red, devuelve `sinEndpoint`). Confirmar con Pablo / dueño de `notificaciones` la ruta y el payload (`DECISION_REQUIRED` de contrato del backend).
  2. **Cuándo pedir el permiso**: supuesto — al pasar la sesión a `activa` (no en el primer arranque anónimo), porque sin sesión no hay a quién asociar el token. Confirmar con Pablo (UX, `pasanaku-app-movil-ux`).
  3. **Clave del payload**: `data.ruta` según el PR #642 (aún sin mergear). Si el emisor cambia la clave, el toque deja de navegar (degrada, no rompe).

## H1 — Archivos de Firebase fuera de git y en su lugar
**CA:** Dado que Pablo descargó la config, cuando se copia a `android/app/` e `ios/Runner/`, entonces git la ignora y ningún commit la contiene.
**DoD:** `git check-ignore -v` sobre ambas rutas devuelve la regla; `git status --porcelain` no las lista; `git log --all --name-only | grep -E 'google-services.json|GoogleService-Info'` vacío.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reglas en `.gitignore` para las dos rutas | `git check-ignore -v` las reconoce | `git check-ignore -v <las dos rutas>` → 2 líneas con `.gitignore:<n>` | HECHO |
| H1.S1.M2 | Copiar los archivos (solo identificadores leídos) | existen, bundle/package correctos, ignorados | `plutil -extract BUNDLE_ID raw` = `bo.aportaya.aportayaMovil`; `jq` package = `bo.aportaya.aportaya_movil`; `git status --porcelain --ignored` los marca `!!` | HECHO |

## H2 — Dependencias de Firebase
**CA:** Dado el SDK de la app, cuando se agregan `firebase_core` y `firebase_messaging`, entonces `pub get` resuelve sin conflictos y el lock queda versionado.
**DoD:** `flutter pub get` exit 0; diff de `pubspec.lock` con las dos entradas.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `flutter pub add firebase_core firebase_messaging` | resuelven 5.2.x / 17.1.x | `flutter pub get` exit 0 + `grep -A3 'firebase_' pubspec.lock` | HECHO |

## H3 — Android nativo
**CA:** Dado el proyecto Android, cuando existe `app/google-services.json` se aplica el plugin de Google Services; cuando no existe, el build compila igual.
**DoD:** H6.S1.M1 y H6.S1.M2 en verde.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Plugin `com.google.gms.google-services` 4.6.0 `apply false` en settings y aplicación condicional en `app/build.gradle.kts` | se aplica solo si el archivo existe | build con/sin archivo (H6.S1.M1/H6.S1.M2) + tarea `processDebugGoogleServices` solo con archivo | HECHO |
| H3.S1.M2 | `POST_NOTIFICATIONS` en el manifiesto final (Android 13+) | el manifiesto mergeado lo declara | `grep POST_NOTIFICATIONS` sobre el manifiesto mergeado del build | HECHO |
| H3.S1.M3 | Comentario de `MainActivity.kt` deja de decir que falta el SDK | el texto describe el estado real | `grep -n Firebase MainActivity.kt` | HECHO |

## H4 — iOS nativo
**CA:** Dado el target Runner, cuando el plist existe se copia al bundle; cuando no, el build no falla; el entitlement de push y el modo de fondo `remote-notification` están declarados.
**DoD:** `flutter build ios --no-codesign --debug` exit 0 con el archivo; el `.app` contiene el plist.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Fase de build «Copiar GoogleService-Info.plist si existe» | copia si está, avisa si no, nunca falla | `ls build/ios/iphoneos/Runner.app/GoogleService-Info.plist` tras H6.S1.M3 | HECHO |
| H4.S1.M3 | Versionar `Package.resolved` de SwiftPM (Firebase iOS 13.2.0 entra por SwiftPM, no por CocoaPods) — descubierta en H6.S1.M3 | el lockfile queda en git, igual en proyecto y workspace | `cmp` de los dos `Package.resolved` + `jq` de `firebase-ios-sdk` | HECHO |
| H4.S1.M2 | `Runner.entitlements` (`aps-environment`) + `CODE_SIGN_ENTITLEMENTS` + `UIBackgroundModes: remote-notification` | declarados en el proyecto | `plutil -lint` de ambos + `grep CODE_SIGN_ENTITLEMENTS project.pbxproj` | HECHO |

## H5 — Adaptador Dart de `AvisosPush` con Firebase
**CA:** Dado un dispositivo con config, cuando la sesión pasa a activa, entonces se inicializa Firebase, se pide permiso, se obtiene el token, se registra (o se declara `sinEndpoint`) y se re-registra al refrescarse; al tocar un aviso se navega por `rutaDelAviso`. Cualquier fallo degrada a `token() == null`, nunca crashea. El token no se loguea.
**DoD:** `flutter analyze` sin issues; `flutter test test/unidad/avisos_push_firebase_test.dart` verde en los tres niveles.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Puerto `RegistroDeDispositivo` + `RegistroDeDispositivoSinEndpoint` (hueco declarado) | sin red, devuelve `sinEndpoint` | test unitario del registro sin endpoint | HECHO |
| H5.S1.M2 | `AvisosPushFirebase` sobre una pasarela inyectable (`PasarelaFirebase`; la real usa firebase_core/messaging) | init protegido, permiso, token, refresh, toques por `data.ruta` | `flutter test test/unidad/avisos_push_firebase_test.dart` | HECHO |
| H5.S1.M3 | Cablear en `plataforma.dart`, `capacidades.dart` honesto y disparo al activar sesión en `CapaDeApertura` | ambas plataformas usan Firebase; Android `soportado`, iOS `degradado` (falta APNs) | `flutter test test/unidad/capacidades_test.dart` | HECHO |
| H5.S1.M5 | Sin `.timeout` en la inicialización de Firebase — bug hallado en H8.S1.M2 (20 «Timer is still pending» en pruebas widget con la app real) | la suite no deja temporizadores vivos | suite completa: `Timer is still pending: 0` | HECHO |
| H5.S1.M4 | Tests en tres niveles (correcto / límite / inválido) con dobles declarados | token válido; refresh, permiso denegado, sin config; init lanza, backend 4xx/5xx/timeout | `flutter test test/unidad/avisos_push_firebase_test.dart test/unidad/avisos_push_firebase_fallas_test.dart` → todos verdes | HECHO |

## H6 — Builds (de a uno)
**CA:** La app compila con y sin config.
**DoD:** códigos de salida 0 pegados en `evidencia/`.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H6.S1.M1 | `flutter build apk --debug` con `google-services.json` | exit 0 | código de salida = 0 | HECHO |
| H6.S1.M2 | `flutter build apk --debug` sin el archivo (movido fuera del repo y restaurado) | exit 0 | código de salida = 0 | HECHO |
| H6.S1.M3 | `flutter build ios --no-codesign --debug` con el plist | exit 0 | código de salida = 0 | HECHO |

## H7 — CI
**CA:** Si existen los secretos, el workflow escribe los archivos antes de compilar; si no, sigue sin push.
**DoD:** YAML válido; secretos listados por `gh secret list`.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H7.S1.M1 | Paso opcional en `apk-de-prueba.yml` y `ci.yml` (`release-ios`) que decodifica `FIREBASE_ANDROID_JSON_B64` / `FIREBASE_IOS_PLIST_B64` solo si están definidos | no debilita guardas existentes | parseo YAML de ambos archivos | HECHO |
| H7.S1.M2 | Cargar los dos secretos sin imprimir su valor | aparecen en el repo | `gh secret list -R PabloArauzCaballero/PasanakuBackend \| grep FIREBASE_` | HECHO |
| H7.S1.M3 | Plazo del paso iOS «deep link (simulador)» 20→30 min, con causa medida (SwiftPM compila Firebase; en dev ya tardaba 17 min 26 s) | el job «Release iOS (macOS)» termina en verde | check-run «Release iOS (macOS)» del nuevo head = success; evidencia `evidencia/H7-plazo-ios.txt` | HECHO — head 031803d2e: «Release iOS (macOS)» success (job 146297527532; deep link 21 min 41 s) y «App — navegación en simulador iOS» success (job 146297527526; portada 13 min 6 s), con los dos plazos en 30; `evidencia/H7-plazo-ios.txt`. #685 mergeado (4fa1a02c0) |

## H8 — Regresión y cierre
**CA:** La suite de la app sigue verde y el PR queda abierto a `dev` sin los archivos.
**DoD:** `flutter analyze` 0 issues; `flutter test` completo con conteo; gitleaks sobre lo staged; PR abierto.
**Estado:** A MEDIAS (ver H8.S1.M2)

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H8.S1.M1 | `flutter analyze` y `dart format` | 0 issues | salida literal | HECHO |
| H8.S1.M2 | `flutter test` suite completa | verde (goldens: se registran, no se regeneran) | salida con conteo | A MEDIAS — **Qué anda:** en Linux (Flutter 3.44.8, head cce618214) los tres scripts de CI de la app pasan: `test:front` +1422, `test:goldens` +322, `test:a11y` +6, exit 0, 0 omitidos; y el `flutter test` sin filtro tiene 0 fallas fuera de `test/capturas/` (+2077 pasan, ~1 omitido real: `test/e2e_local/cliente_refresco_backend_test.dart`, «requiere backend identidad local»). **Qué no anda:** el `flutter test` sin filtro da `+2077 ~1 -1907`, exit 1: los 1907 son de `test/capturas/` (1894 con «Could not be compared against non-existent file»; las 13 restantes se desglosaron y corrigieron en H8.S1.M4-M6). Clasificación 80.4 (R2 de #709 refutó «13 sin desglosar = DATA»; ver H8.S1.M4-M6): 1894 son DATA (línea base ausente a propósito, no versionada por `scripts/ci/sin_capturas.sh`); las otras 13 eran 6 PRODUCT_BUG (UnmountedRefException), 6 TEST_BUG (variable de pintado) y 1 TEST_BUG de inventario (9 rutas sin capturar), ya corregidas. Cifras: 1918 líneas `[E]` = 1907 nombres únicos + 11 repetidos. **Qué falta:** decisión de Pablo sobre el alcance del DoD: «completo» = los 3 scripts de CI (ya verdes) o el directorio `test/` entero (exigiría regenerar capturas, lo que se pidió no ejecutar). **Dónde quedó:** solo docs, `evidencia/H8S1M2-flutter-test-sin-filtro.txt` y `H8S1M2-salida-cruda-scripts-linux.txt` |
| H8.S1.M4 | Corregir PRODUCT_BUG: `SeguimientoDelAlta.liberarCapturas` usa `ref` tras el cierre del alcance (callback post-frame de `dispose` de `PantallaDeSubidaDelExpediente`; 6 fallas, 'subida' x5 + 'recargar 360 claro') | Dado un alcance de Riverpod ya cerrado, cuando corre el callback pendiente, entonces no lanza `UnmountedRefException` (guard `if (!ref.mounted) return;`, patrón de `notifier_alta.dart:99`) | `flutter test test/capturas` → 0 `UnmountedRefException` (`evidencia/H8S1M2-capturas-tras-correcciones.txt`); reproducción previa: `pie_desplazable_200_test.dart` solo, 'subida 360 claro texto 200 %' | HECHO |
| H8.S1.M5 | Corregir TEST_BUG: `montarRuta` (matriz.dart) pone `debugDisableShadows=false` y solo lo restaura en `salir`; si el test falla antes, el siguiente (contrato-de-organizador 100 %, 6 fallas) arranca con la variable cambiada | Dado un test que falla antes de `salir`, cuando arranca el siguiente, entonces `debugDisableShadows` vuelve a `true` (`addTearDown`) | misma corrida: 0 'painting debug variable' | HECHO |
| H8.S1.M6 | Corregir TEST_BUG de inventario: 9 rutas registradas (`/conversaciones` x4, `/alianzas/tienda`, `mis-compras`, `socios/:socioId`, `:publicacionId`, `/pasanaku/mi-cuenta-de-cobro`) sin captura ni exclusión | Dado `rutas*.dart`, cuando corre `inventario_test`, entonces `declaradas − cubiertas` y `cubiertas − declaradas` están vacíos, sin sacar rutas del chequeo (se agregan a `pantallasDeCaptura`; sin generar .png) | `flutter test test/capturas/rediseno/inventario_test.dart` → All tests passed; `flutter test test/capturas`: 2164 fallas = 2164 'non-existent file' | HECHO |
| H8.S1.M3 | PR a `dev` vía REST | PR abierto, sin config en ningún commit | `gh api .../pulls` + `git log --all --name-only \| grep …` vacío | HECHO |

## Riesgos y bloqueos previstos

| Riesgo | Impacto | Mitigación |
|---|---|---|
| Entrega real en iOS sin clave APNs (.p8) en Firebase | iOS obtiene token pero no recibe avisos | Depende de Pablo (subir la .p8 en la consola de Firebase); iOS se declara `degradado` en `capacidades.dart` |
| El perfil de aprovisionamiento de TestFlight no tiene la capacidad Push | El export del IPA firmado puede fallar por el entitlement `aps-environment` | Pablo habilita Push Notifications en el App ID; se declara en el reporte |
| Envío desde el backend necesita cuenta de servicio (JSON) | Sin ella el emisor del PR #642 no entrega | Fuera de alcance; depende de Pablo |
| No hay endpoint de alta de token | El backend no sabe a quién mandar | Puerto + doble en tres niveles (regla 65); `DECISION_REQUIRED` al dueño de `notificaciones` |
| google-services 4.6.0 con AGP 9.0.1 | Build Android podría fallar | Se verifica en H6.S1.M1; si falla, causa raíz |
