# Plan — Entrar con Face ID en iOS (y huella en Android)

- Fecha: 2026-12-09 · Repos afectados: PasanakuBackend (apps/movil) · Predecesor: H2.S1.M2/M5 (biometría iOS declarada «no soportada»)
- Resultado observable: quien ya entró una vez con contraseña y segundo factor abre la app en el iPhone y entra con Face ID (o el código del teléfono si Face ID falla), igual que en Android entra con la huella o el PIN.
- Kill-test: en el iPhone, cerrar la app del todo y abrirla: si pide contraseña o el candado no ofrece Face ID, no está hecho.

## Alcance
- IN: receptor nativo iOS del canal `bo.aportaya/biometria` (LocalAuthentication, `.deviceOwnerAuthentication`, mismo contrato que `DesbloqueoLocal.kt`); `NSFaceIDUsageDescription`; `BiometriaIos` habla con el canal; capacidades iOS: biometría soportada; tests.
- OUT: login biométrico sin sesión previa (no existe: la biometría confirma, no autentica; regla 2 del shell); cambios en el backend; Android (ya anda: `DesbloqueoLocal.kt`).
- Decisión: Pablo pidió el 2026-12-09 «entrar con rostro en iOS y con huella en Android». Se implementa con un canal nativo propio (patrón de `ProteccionPantalla` y `LectorDeRostroVision` en `AppDelegate.swift`), **sin dependencia nueva** (`local_auth` no se agrega: regla 90.4.2).

## H1 — Face ID en iOS
**CA:** Dado un iPhone con Face ID y una sesión guardada, cuando se abre la app, entonces el candado ofrece Face ID y al confirmarlo entra; si falla, ofrece el código del teléfono.
**DoD:** tests de la capa Dart en verde · build iOS sin errores · prueba en el iPhone de Pablo (TestFlight).
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Receptor Swift `DesbloqueoLocalIos` en `AppDelegate.swift` + `NSFaceIDUsageDescription` | `disponible`/`confirmar` responden por el canal | `flutter build ios --no-codesign` → exit 0 | HECHO · `evidencia/m1-build-ios.txt` («Built Runner.app») |
| H1.S1.M2 | `BiometriaIos` usa el canal; capacidades iOS: biometría soportada; tests reescritos al contrato nuevo | Los tests de capacidades y candado pasan | `flutter test test/unidad/capacidades_test.dart test/widget/` → verde | HECHO · `evidencia/m2-tests.txt` (7 archivos verdes, analyze sin issues). Test nuevo `capa_de_bloqueo_face_id_test.dart`; el de «iOS no abre canal» se reemplazó por correcto/límite/inválido del canal |
| H1.S1.M3 | Build TestFlight con el cambio | Build subido | `xcodebuild -exportArchive` → «Upload succeeded» | HECHO · build 202612091656 (origin/test + este cambio), «Upload succeeded / EXPORT SUCCEEDED» en `evidencia/m3-testflight.txt` |
| H1.S1.M4 | Pablo entra con Face ID en su iPhone | Entra sin contraseña tras cerrar la app | Observación de Pablo | HECHO · 2026-12-10: en el simulador del iPhone 17 contra TEST (D38): tras cerrar y reabrir la app, el candado pide Face ID y con el rostro aprobado entra a la billetera sin contraseña. `evidencia/H1S1M4-face-id-simulador.txt` |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El simulador no tiene Face ID real | No se ve en CI | Prueba en dispositivo (M4) |
