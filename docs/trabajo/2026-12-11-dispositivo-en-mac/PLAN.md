# Plan — Filas de dispositivo en el simulador y el emulador de la Mac (D38)

- Fecha: 2026-12-11 · Repos afectados: PasanakuBackend · Predecesor: dec11 lote15 (pruebas `integration_test/telefono`), lotes 16 y 17 (sin KVM en la nube)
- Resultado observable: las pruebas `integration_test/telefono/t*` corren en el simulador iOS o el AVD de la Mac sin una persona delante, y cada fila de dispositivo queda con su veredicto según D38.
- Kill-test: `t04_candado_test.dart` en el simulador queda esperando la confirmación humana hasta vencer.

## Alcance
- IN: confirmación de los pasos manuales por el puente local; correr t04, t05, t09 y las que el simulador o el AVD permitan; actualizar las filas con su veredicto.
- OUT: rostro real, cámara física, iPhone con TestFlight y rendimiento en gama media (D38 los declara fuera del emulador).
- Ambigüedades registradas: ninguna nueva.

## H1 — Filas de dispositivo con veredicto en la Mac
**CA:** Dado el simulador o el AVD, cuando corre cada prueba del lote 15, entonces su fila queda HECHO (PASS, declarando el dispositivo y lo no cubierto) o A MEDIAS con el motivo.
**DoD:** salida de cada corrida en `evidencia/`.
**Estado:** A MEDIAS

### H1.S1 — Confirmación sin manos
**CA:** la prueba acepta la confirmación por el puente además del botón.
**DoD:** corrida de t04 en el simulador sin tocar la pantalla.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `pedirManos` consulta `/manos` del puente; el puente sirve y consume la respuesta que deja la persona u operador en `<capturas>/.manos` | una respuesta `listo` en el archivo cierra el diálogo como «Listo»; `no` como «No pude»; sin archivo sigue esperando | `python3 scripts/puente_telefono.py` + `curl /manos` → `listo` una vez y vacío después; `dart analyze integration_test/telefono` sin errores | HECHO · 2026-12-10: HECHO · `evidencia/H1S1M1-puente-manos.txt` (vacío → listo una vez → vacío; dart analyze sin errores) |
| H1.S2.M1 | t04 candado en el simulador iOS | `FILA|…|PASS` | `evidencia/t04-candado-simulador.txt` | HECHO · 2026-12-10: HECHO · t04 PASS en las 3 filas, `evidencia/candado-y-splash-D38.txt` |
| H1.S2.M2 | t05 rendimiento en el simulador o AVD | `FILA|…|PASS` con cuadros medidos | `evidencia/t05-rendimiento.txt` | A MEDIAS — Qué anda: el script corre profile/release con `flutter drive` (antes `flutter test --profile` no existía y t05/t01-release no arrancaban en ningún equipo); en debug, t05 en el AVD Android 16 entra con la cuenta sintética y mide 122 cuadros. Qué no anda: en profile sobre el AVD el login no llega a la billetera en 40 s (en debug sí; red al host de TEST verificada con ping y TCP 443); las capturas de Android salen negras por la protección de pantalla de la app, así que no se vio en qué pantalla queda. Qué falta: causa del login en profile (log de red de la app en profile) y una corrida en gama media real; los números de debug en emulador con GPU por software no valen como rendimiento. Dónde quedó: `scripts/verificar_en_telefono.sh`, `apps/movil/test_driver/telefono.dart`; las 5 filas de rendimiento siguen A MEDIAS (D38 excluye gama media). **dec11 lote21 (sin emulador ni SDK de Android en la nube; dl.google.com bloqueado, no se pudo armar el APK):** hipótesis muertas por código: (1) `android/app/src/profile/AndroidManifest.xml:5` declara INTERNET y la corrida usa https, así que `usesCleartextTraffic` (solo debug) no aplica; (2) `kDebugMode` solo gobierna `lib/dominio/diagnostico_api.dart` (logs); el gateway usa `kReleaseMode` (`cliente.dart:49`) y en profile es false, sin pinning ni interceptores por modo; (3) `flutter drive` recibe los mismos `--dart-define` que `flutter test` (`verificar_en_telefono.sh`); (4) `FlutterPlugin.kt:207-209` crea profile con `initWith(debug)` y el R8 solo se activa en release (:217), sin proguard en el repo; (5) el driver es `integrationDriver()` sin lógica. Causa NO demostrada. Cambios: el profile ahora escribe los diagnósticos de API en logcat (antes mudo: `kDebugMode`), `entrar()` imprime `PASO login-sin-billetera (con los textos visibles)` si el login no llega, y `CAPTURAS_PERMITIDAS=true` (solo si no es release; `proteccion_pantalla_android_test.dart` prueba que en release se ignora) evita las capturas negras. Verificación en la Mac: `scripts/verificar_en_telefono.sh android <id> t05_rendimiento_test.dart` y leer `PASO login-sin-billetera` y `API rechazo` en la salida. |
| H1.S1.M2 | `verificar_en_telefono.sh` entrega las líneas `FILA/MANOS` al momento (`grep --line-buffered`); el diálogo de manos se cierra por el puente sin tocar (el candado puede taparlo); las filas que comparten recorrido heredan los fallos de la primera | sin esto el operador recibe los pedidos al final y las filas compartidas salen PASS aunque el recorrido falle | corrida de t04 en el simulador con los pasos confirmados al momento | HECHO |
| H1.S3.M1 | Splash nativo con marca (iOS y Android, claro y oscuro): `t.bg` liso y el isotipo `Marca` de 88 pt al centro, igual que el candado | hoy los dos splash son el blanco por defecto de Flutter (`LaunchImage*.png` de 68 bytes, imagen comentada en `launch_background.xml`) | captura del splash en el simulador iOS (claro y oscuro) y `flutter build apk --debug` sin errores | HECHO · 2026-12-10: HECHO · splash de marca visto en simulador iOS (claro/oscuro, app suspendida antes de main) y AVD Android 16; APK debug compila. `evidencia/candado-y-splash-D38.txt` |
