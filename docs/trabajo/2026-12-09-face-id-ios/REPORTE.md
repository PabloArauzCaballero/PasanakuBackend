# Reporte — Entrar con Face ID en iOS (y huella en Android)

> **AVANCE: 3 / 4 — 75,0 %.**

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `pablo/movil/face-id-ios`
- Peldaño de evidencia alcanzado: `TESTED` (capa Dart) y `RUNS` (build iOS). Falta `VERIFIED` en el iPhone.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Receptor `DesbloqueoLocalIos` (LocalAuthentication, Face ID + código) en `AppDelegate.swift` y `NSFaceIDUsageDescription` | `flutter build ios --release --no-codesign` | PASS · `evidencia/m1-build-ios.txt` |
| H1.S1.M3 | TestFlight 202612091656 subido con Face ID (compilado desde origin/test + este cambio) | `xcodebuild -exportArchive` | PASS · `evidencia/m3-testflight.txt` |
| H1.S1.M2 | `BiometriaIos` habla por `bo.aportaya/biometria`; iOS: biometría soportada; el candado dice «Entrar con Face ID o código» en iPhone | `flutter test` (7 archivos) + `flutter analyze` | PASS · `evidencia/m2-tests.txt` |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4 | TODO | Pablo abre la app en su iPhone con la sesión guardada |

## Evidencia
- `evidencia/m1-build-ios.txt`, `evidencia/m2-tests.txt`.

## No cubierto
- El diálogo real de Face ID: el simulador y los tests no lo abren; se prueba en el iPhone (M4).
- Goldens del candado: los tests usan plataforma Android por defecto (texto sin cambio); los compara el job de Linux del CI.

## Desvíos del plan
ninguno

## Riesgos residuales
- La biometría desbloquea la sesión guardada; si el token de refresco venció, se pide la contraseña (por diseño: la biometría confirma, no autentica).

## Decisiones y ambigüedades
- Canal nativo propio en vez de `local_auth`: sigue el patrón de `ProteccionPantalla` y `LectorDeRostroVision` y no agrega dependencia (regla 90.4.2).
- `.deviceOwnerAuthentication` (Face ID con el código del teléfono como respaldo), igual que Android con huella o PIN.
