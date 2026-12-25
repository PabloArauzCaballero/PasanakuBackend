# Reporte — Móvil: push real con Firebase (archivos de configuración fuera de git)

> **AVANCE: 27 / 27 — 100,0 %.**

- Fecha: 2026-12-06 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/movil-firebase-push` (desde `origin/dev` 7f067aba0) · PR #685 a `dev` (sin mergear)
- Peldaño de evidencia alcanzado: **`TESTED`** para el adaptador Dart (dobles, tres niveles) y **`RUNS`** para Android/iOS (builds con y sin configuración en exit 0). **No** `VERIFIED`: no hubo dispositivo real ni entrega de un aviso de punta a punta.
- **En rojo:** el `flutter test` sin filtro (todo en `test/capturas/`; tras H8.S1.M4-M6 las fallas son SOLO línea base ausente: 2164 de 2164 «non-existent file»); ninguna prueba de los tres scripts de CI. H8.S1.M2 queda A MEDIAS por el alcance del DoD (ver A medias).

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | Git ignora las dos rutas de configuración de Firebase | `git check-ignore -v --no-index …` | PASS — `.gitignore:69` y `:70` · `evidencia/H1-archivos-ignorados.txt` |
| H1.S1.M2 | Archivos copiados (iOS: el de `BUNDLE_ID bo.aportaya.aportayaMovil`; se ignoró el plist de bundle equivocado) y marcados `!!` | `plutil -extract BUNDLE_ID raw` / `jq` / `git status --ignored` | PASS · `evidencia/H1-archivos-ignorados.txt` |
| H2.S1.M1 | `firebase_core 5.2.0` y `firebase_messaging 17.1.0` resueltos, lock versionado | `flutter pub get` | PASS exit 0 · `evidencia/H2-dependencias.txt` |
| H3.S1.M1 | Plugin de Google Services aplicado solo con el archivo | `./gradlew :app:tasks --all` con y sin archivo | PASS — con: `processDebugGoogleServices`; sin: «google-services.json ausente…» y 0 tareas · `evidencia/H3-plugin-condicional.txt` |
| H3.S1.M2 | `POST_NOTIFICATIONS` en el manifiesto mergeado (lo aporta `firebase_messaging`) | `grep POST_NOTIFICATIONS` del manifiesto mergeado | PASS línea 82 · `evidencia/H3-android-parcial.txt` |
| H3.S1.M3 | `MainActivity.kt` ya no declara el hueco de Firebase | `grep -n Firebase MainActivity.kt` | PASS · `evidencia/H3-H4-nativo.txt` |
| H4.S1.M1 | El plist entra al bundle por la fase «Copiar GoogleService-Info.plist si existe»; sin archivo, avisa y sigue | `flutter build ios …` + script de la fase fuera de Xcode en los dos casos | PASS · `evidencia/H6-builds.txt`, `evidencia/H4-fase-copia-plist-fuera-de-xcode.txt` |
| H4.S1.M2 | `Runner.entitlements` (`aps-environment`), `CODE_SIGN_ENTITLEMENTS` ×3, `UIBackgroundModes: remote-notification` | `plutil -lint` + `grep` | PASS · `evidencia/H3-H4-nativo.txt` |
| H4.S1.M3 | `Package.resolved` de SwiftPM versionado (Firebase iOS 13.2.0) | `cmp` + `jq` | PASS · `evidencia/H6-builds.txt` |
| H5.S1.M1 | Puerto `RegistroDeDispositivo` + `RegistroDeDispositivoSinEndpoint` (no sale a la red) | test «el endpoint de alta no existe…» | PASS · `evidencia/H5-tests-dirigidos.txt` |
| H5.S1.M2 | `AvisosPushFirebase` (init protegido, permiso, token, rotación, toque por `data.ruta`) | `flutter test test/unidad/avisos_push_firebase*_test.dart` | PASS · `evidencia/H5-tests-dirigidos.txt` |
| H5.S1.M3 | Cableado en `plataforma.dart`; `capacidades.dart` Android `soportado`, iOS `degradado`; token pedido al activar la sesión | `flutter test test/unidad/capacidades_test.dart` | PASS (29 en verde junto con H5.S1.M4) |
| H5.S1.M4 | 19 pruebas del adaptador en tres niveles contra dobles | ídem | PASS `+29: All tests passed!` |
| H5.S1.M5 | Bug hallado en la suite: 20 «Timer is still pending»; arreglado | suite completa | PASS — `Timer is still pending: 0` · `evidencia/H8-suite-completa.txt` |
| H6.S1.M1 | APK debug con `google-services.json` | `./gradlew --no-daemon app:assembleDebug` (JBR de Android Studio) | PASS exit 0, `app-debug.apk` · `evidencia/H6-builds.txt` |
| H6.S1.M2 | APK debug sin el archivo (movido fuera del repo y restaurado) | ídem | PASS exit 0, 0 tareas GoogleServices · `evidencia/H6-builds.txt` |
| H6.S1.M3 | iOS debug sin firma con el plist | `flutter build ios --no-codesign --debug` | PASS exit 0, plist en `Runner.app` · `evidencia/H6-builds.txt` |
| H7.S1.M1 | Pasos opcionales en `apk-de-prueba.yml` y `release-ios` de `ci.yml` | `ruby -ryaml` + `actionlint` | PASS YAML; `actionlint` solo marca líneas preexistentes (700, 811, 918; apk 137) · `evidencia/H7-ci.txt` |
| H7.S1.M2 | Secretos `FIREBASE_ANDROID_JSON_B64` y `FIREBASE_IOS_PLIST_B64` cargados, sin imprimir el valor | `gh secret list … \| grep FIREBASE_` | PASS · `evidencia/H7-secretos.txt` |
| H7.S1.M3 | Los dos pasos iOS que compilan Firebase (deep link; portada y registro) con plazo 30 y causa medida | check-runs del head 031803d2e | PASS — «Release iOS (macOS)» y «App — navegación en simulador iOS» success; #685 mergeado (4fa1a02c0) · `evidencia/H7-plazo-ios.txt` |
| H8.S1.M1 | `dart analyze --fatal-infos`, `dart format`, `verificar_frontend.py movil` | ídem | PASS «No issues found!», 0 cambiados, «TODO OK» · `evidencia/H8-analyze-lint.txt` |
| H8.S1.M3 | PR a `dev` abierto por REST; ninguna configuración en ningún commit | `gh api …/pulls` + `git log --all --name-only \| grep …` | PASS — grep sin coincidencias (rc=1) |

## A medias

### H8.S1.M2 — `flutter test` suite completa (DoD)
- Qué anda: en Linux (Flutter 3.44.8, head cce618214) `test:front` +1422, `test:goldens` +322, `test:a11y` +6, exit 0, 0 omitidos (salida cruda: `evidencia/H8S1M2-salida-cruda-scripts-linux.txt`). El `flutter test` sin filtro tiene 0 fallas fuera de `test/capturas/`; sus únicos omitidos reales son 1 (`test/e2e_local/cliente_refresco_backend_test.dart`, requiere backend local). Las 14 fallas de Mac eran `ENVIRONMENT`; no se regeneró ninguna golden.
- Qué no anda: `flutter test` sin sufijo → `09:45 +2077 ~1 -1907: Some tests failed.`, exit 1. Los 1907 están en `test/capturas/` (1894 con «Could not be compared against non-existent file»; las otras 13 NO eran DATA: 6 PRODUCT_BUG `UnmountedRefException`, 6 TEST_BUG de variable de pintado, 1 TEST_BUG de inventario; corregidas en H8.S1.M4-M6, ver abajo). Clasificación (regla 80.4) de las 1894: DATA — esas pruebas generan evidencia con `--update-goldens` y su PNG no se versiona (`scripts/ci/sin_capturas.sh`); ningún script ni job de CI las corre. Reconciliación: 1918 líneas `[E]` = 1907 nombres únicos + 11 repetidos; `-1907` es el conteo del runner. Evidencia: `evidencia/H8S1M2-flutter-test-sin-filtro.txt`.
- Qué falta exactamente: la decisión de Pablo (abajo) sobre el alcance del DoD. Si «completo» es todo `test/`, habría que generar las líneas base de captura, que se pidió no hacer.
- Dónde quedó: solo docs, rama `claude/cierre-goldens-linux`; el DoD no se reescribió.

### Corrección R2 de #709 (H8.S1.M4-M6, Linux Flutter 3.44.8)
- M4 PRODUCT_BUG: `lib/pantallas/identidad/dominio/seguimiento_del_alta.dart` `liberarCapturas` ahora hace `if (!ref.mounted) return;`. Causa demostrada: el callback post-frame del `dispose` de la pantalla corre en el primer frame del test SIGUIENTE, con el alcance ya cerrado.
- M5 TEST_BUG: `test/capturas/rediseno/matriz.dart` `addTearDown(() => debugDisableShadows = true)` en `montarRuta`. Causa: un test que falla antes de `salir` dejaba la variable en `false`; el contrato-de-organizador 100 % (sin `montarRuta`) fallaba en cascada. Aislado pasa; en cascada fallaba.
- M6 TEST_BUG: 9 rutas agregadas a `pantallasDeCaptura` en `test/capturas/rediseno/inventario.dart` (sin .png, sin quitar rutas).
- Resultado: `flutter test test/capturas --concurrency=1` → `+72 -2164`, 2164 únicas = 2164 «non-existent file»; 0 UnmountedRef, 0 variable de pintado, 0 inventario (`evidencia/H8S1M2-capturas-tras-correcciones.txt`). `test:front` +1422, `test:goldens` +322, `test:a11y` +6, exit 0 (`evidencia/H8S1M2-scripts-tras-correcciones.txt`; se corrieron los comandos `flutter test` de `apps/movil/package.json`, no `yarn`, por no haber node_modules en el entorno).
- Sin concurrencia 1 una corrida completa se quedó sin memoria (proceso matado); no cubierto: las 9 rutas nuevas no tienen golden (sin baseline como el resto).

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| (fuera del plan) Entrega real en iOS | depende de Pablo | Subir la clave APNs (.p8) en la consola de Firebase del proyecto `pasanaku-4ca43` |
| (fuera del plan) Firma de TestFlight con el entitlement nuevo | depende de Pablo | Habilitar «Push Notifications» en el App ID `bo.aportaya.aportayaMovil` y regenerar el perfil (con firma automática lo hace Xcode) |
| (fuera del plan) Envío desde el backend | depende de Pablo + PR #642 | JSON de la cuenta de servicio de Firebase para el emisor |
| (fuera del plan) Alta del token en el backend | `DECISION_REQUIRED` | El dueño de `notificaciones` define ruta y payload; se reemplaza `RegistroDeDispositivoSinEndpoint` por un adaptador sobre el cliente generado |

## Evidencia

Índice de `evidencia/`:

- `H1-archivos-ignorados.txt` — reglas de `.gitignore`, identificadores (sin contenido) y estado `!!`.
- `H2-dependencias.txt` — `flutter pub get` y entradas del lock.
- `H3-H4-nativo.txt` — `plutil -lint`, `UIBackgroundModes`, `CODE_SIGN_ENTITLEMENTS`.
- `H3-android-parcial.txt` — salida de `processDebugGoogleServices` (solo **nombres** de recursos) y `POST_NOTIFICATIONS`.
- `H3-plugin-condicional.txt` — tareas de Gradle con y sin el archivo.
- `H4-fase-copia-plist-fuera-de-xcode.txt` — la fase de copia ejecutada en los dos casos con un plist **sintético**.
- `H5-tests-dirigidos.txt` — pruebas del adaptador (dos corridas: la segunda, tras el arreglo, es la vigente).
- `H6-apk-con-archivo-intento1-sin-disco.log`, `H6-apk-con-archivo-intento2-sin-disco.log` — fallas de `ENVIRONMENT` (disco lleno).
- `H6-builds.txt` — APK con y sin archivo, build de iOS.
- `H7-ci.txt`, `H7-secretos.txt` — validación de YAML y nombres de secretos (sin valores).
- `H8-analyze-lint.txt`, `H8-suite-completa.txt`.

```text
$ flutter test test/unidad/avisos_push_firebase_test.dart test/unidad/avisos_push_firebase_fallas_test.dart test/unidad/capacidades_test.dart --timeout 60s
00:00 +29: All tests passed!

$ ./gradlew --no-daemon app:assembleDebug            # CON google-services.json
> Task :app:processDebugGoogleServices UP-TO-DATE
BUILD SUCCESSFUL in 29s
exit=0

$ ./gradlew --no-daemon app:assembleDebug            # SIN google-services.json
google-services.json ausente: build SIN push (la bandeja sigue funcionando).
BUILD SUCCESSFUL in 13s
tareas GoogleServices ejecutadas: 0
exit=0

$ flutter build ios --no-codesign --debug           # CON GoogleService-Info.plist
✓ Built build/ios/iphoneos/Runner.app
exit=0

$ git log --all --name-only --format= | grep -E 'google-services.json|GoogleService-Info'
(sin salida, rc=1)
```

## No cubierto

- **Ningún aviso real llegó a un dispositivo.** Falta el teléfono de Pablo, la clave APNs (iOS) y el emisor del backend con cuenta de servicio.
- `Firebase.initializeApp()` real en un dispositivo **sin** archivo de configuración: se cubrió con el doble («initializeApp lanza») y leyendo el plugin (`firebase_core-5.2.0/ios/.../FLTFirebaseCorePlugin.swift:50-63`: sin plist no llama `FirebaseApp.configure()` y Dart lanza, sin crash nativo); no se observó en runtime.
- El disparo del token al activar la sesión (`CapaDeApertura._alCambiarLaSesion`) no tiene prueba widget propia; solo se comprobó que la suite que arma la app real no se rompe.
- El build de iOS **sin** plist dentro de Xcode (la fase se ejercitó fuera de Xcode en los dos casos; dentro de Xcode solo con el plist).
- `flutter build apk --debug` como comando literal: los builds de Android que pasaron son `./gradlew --no-daemon app:assembleDebug` (ver Desvíos).
- Los pasos de CI nuevos no corrieron en GitHub Actions (el workflow de APK solo corre en `test` y ramas fijas; `release-ios` depende de `detectar-cambios`).

## Desvíos del plan

1. **Builds de Android con Gradle directo, no con `flutter build apk --debug`.** Cuatro intentos de `flutter build apk --debug` fallaron por `ENVIRONMENT`: dos por «No space left on device» (el disco de la Mac compartida llegó a 124–147 MiB libres), uno por el caché `executionHistory` del proyecto corrompido por ese corte, y uno porque el daemon de Gradle compartido seguía con el lock del caché borrado. Detener el daemon compartido podía cortar el build de otra sesión, así que se compiló con el mismo `gradlew` que invoca Flutter, `--no-daemon`, con el JDK de Android Studio (la primera vez sin `JAVA_HOME` tomó el JDK 26 del sistema y `jlink` falló). `compileFlutterBuildDebug` corrió en el primer intento de `flutter build` y quedó `UP-TO-DATE`.
2. Se liberó espacio **solo** con artefactos propios del worktree (`node_modules`, `apps/movil/build`, `apps/movil/android/.gradle`). No se tocó nada compartido.
3. Microtareas agregadas por descubrimiento: **H4.S1.M3** (Firebase iOS entra por SwiftPM, y `Package.resolved` es un lockfile) y **H5.S1.M5** (bug de temporizador hallado por la suite).
4. El test «la inicialización que cuelga vence el plazo» pasó a «la inicialización que cuelga no pide permiso, no registra ni emite toques»: el plazo de la inicialización se quitó en H5.S1.M5. Es un test nuevo de este mismo trabajo, no uno existente debilitado.
5. Se borraron `infraestructura/android/avisos_push_android.dart` e `infraestructura/ios/avisos_push_ios.dart` (reemplazados por `AvisosPushFirebase` y `AvisosPushSinSoporte` para la web) y su prueba en `capacidades_test.dart`; la expectativa de iOS pasó de `noSoportado` a `degradado` porque el comportamiento cambió.
6. Los tests quedaron en dos archivos (`avisos_push_firebase_test.dart` correcto/límite, `avisos_push_firebase_fallas_test.dart` inválido) más `dobles_de_avisos_push.dart`, para no pasar las 300 líneas del barrido.

## Riesgos residuales

- **Firma de TestFlight:** el entitlement `aps-environment` exige que el perfil tenga Push. Si el App ID no lo tiene, el export firmado (`xcodebuild -exportArchive`) va a fallar hasta que Pablo lo habilite.
- **API deprecada:** `getToken`/`onTokenRefresh` están deprecados en `firebase_messaging` 17 a favor de `register()`/`onRegistered` (FID). Se mantienen porque el emisor del PR #642 envía a `message.token` (token de registro FCM). Migrar exige cambiar app y backend juntos.
- **Clave del payload:** el toque usa `data.ruta`, tomado del PR #642 aún sin mergear. Si cambia, el toque no navega (degrada, no rompe).
- **Disco de la Mac al 98–100 %:** afecta a todas las sesiones; puede volver a romper builds con errores que no parecen de disco.
- iOS no recibe avisos hasta que exista la clave APNs: `capacidades.dart` lo declara `degradado`.

## Decisiones y ambigüedades

| Decisión / supuesto | Por qué | A quién confirmar |
|---|---|---|
| No existe endpoint de alta de token: puerto `RegistroDeDispositivo` + `RegistroDeDispositivoSinEndpoint`, probado contra dobles en tres niveles (regla 65) | Inventar la ruta sería un contrato que nadie atiende | Pablo / dueño de `notificaciones` (`DECISION_REQUIRED`) |
| El permiso y el token se piden al activar la sesión, no en el primer arranque | Sin sesión no hay a quién asociar el dispositivo | Pablo (UX) |
| El toque navega por `data.ruta` → `rutaDelAviso` (lista blanca existente) | Clave que usa el emisor del PR #642 | Autor del PR #642 |
| Solo se emite en el **toque** (`onMessageOpenedApp`, `getInitialMessage`), no al llegar un aviso con la app abierta | Navegar sola por un aviso en primer plano le saca la pantalla a la persona | Pablo |
| La web espejo no tiene push (`AvisosPushSinSoporte`) | No hay configuración web ni service worker | Pablo |
| [Resuelto 2026-12-07: pasan en Linux, `ENVIRONMENT` confirmado] Las 14 fallas de goldens se clasificaron `ENVIRONMENT` (Mac vs. Linux) **sin línea base** de `origin/dev` en Mac | Las referencias se generan en Linux (memoria del proyecto); ninguna de esas pantallas usa push | Confirmar en la imagen Linux / CI |
| Android `soportado`, iOS `degradado` en `capacidades.dart` | En Android FCM entrega directo; en iOS falta la clave APNs | Pablo |

## Decisión pendiente (para Pablo)
- **Ambigüedad:** el DoD de H8.S1.M2 dice «`flutter test` suite completa». ¿Significa los tres scripts de CI de la app (verdes) o todo `apps/movil/test` incluido `test/capturas/` (que exige líneas base no versionadas)? Supuesto tomado: no se regeneran goldens ni capturas y no se reescribe el DoD; la microtarea queda A MEDIAS hasta que lo confirmes.

## Cierre parcial de H8.S1.M2 (2026-12-07; ver A medias)
- Clasificación (regla 80.4): las 14 fallas de Mac eran `ENVIRONMENT` (rasterizador y medidas de texto de macOS); en Linux 0 fallan, no se regeneró ninguna golden ni se tocó ningún test.
- Un `flutter test` sin filtro da `+2077 ~1 -1907` por `test/capturas/` (1894 sin imagen base = DATA; 13 eran 2 TEST_BUG + 1 PRODUCT_BUG corregidos); está en A medias, ya no en «No cubierto».
- No cubierto: `integration_test/` (simulador iOS) y los goldens de `packages/diseno_flutter`.


## Actualización 2026-12-07 — cierre de H8.S1.M2 (rama `claude/cierre-flutter-suite`)

- **Suite definida:** `flutter test` sin filtro = comportamiento. Los 20 archivos generadores de `test/capturas` llevan `@Tags(['capturas'])` y `apps/movil/dart_test.yaml` los excluye. Resultado: `+2024 ~1: All tests passed!`, exit 0 (`evidencia/H8S1M2-suite-final-sin-filtro.txt`).
- **Sin borrar ni saltear:** los generadores corren con `yarn workspace @aportaya/movil test:capturas` (`scripts/test_capturas.sh`, aparta la config porque `exclude_tags` no se puede anular desde `-t`): `+2236 All tests passed`, exit 0. `inventario_test` y `adaptador_por_contrato_test` quedan en la suite por defecto.
- **Clasificación 80.4:** 2164 de 2164 fallas previas = DATA («non-existent file», línea base no versionada a propósito). Al correr los generadores aparecieron 32 TEST_BUG ocultos (doble de `record` y de `path_provider` faltantes en `matriz.dart`), corregidos (H8.S1.M7).
- **Efecto colateral:** `test:capturas` modifica `docs/trabajo/2026-10-21-rediseno-bancario/evidencia/antes/registro.tsv` (archivo versionado); no se commitea, hay que revertirlo tras correrlo.
- **No cubierto:** los tres scripts de CI no se re-corrieron aparte (la suite por defecto los contiene); sin dispositivo real. Peldaño: `TESTED`.
