> **AVANCE: 5 / 6 — 83,3 %.** (la fila restante son las 4 filas del plan premium que exigen dispositivo físico; el plan premium queda en 209 / 213)

# Reporte — dec7 atlas premium

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec7-atlas-premium-20261210` (desde `pablo/tren2-20261210` + `claude/dec6-atlas-20261210`)
- Peldaño de evidencia: app Flutter y `diseno_flutter` **TESTED** (Linux, Flutter 3.44.8, sin dispositivo). Este trabajo no cambia código de producto: solo resuelve un conflicto de merge.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Merge de dec6-atlas con 3 conflictos resueltos | `flutter analyze --no-pub`; `dart format --set-exit-if-changed lib test`; `verificar_frontend.py movil` | «No issues found», 0 cambios de formato, «TODO OK» |
| H1.S1.M2 | Flutter 3.44.8 + clientes + tokens | `flutter --version` | Dart 3.12.2, revisión 058e0af2c2 |
| H1.S1.M3 | Goldens canónicos en Linux | `flutter test test/goldens` (app); `flutter test test/a11y test/unidad test/widget test/goldens` (diseño) | app 440 PASS · diseño 522 PASS · `evidencia/*.txt` |
| H1.S1.M4 | Regresión móvil | `flutter test test/unidad test/widget test/contrato test/identidad test/pasanaku test/billetera test/navegacion test/alianzas` | 1555 PASS |
| H1.S1.M5 | Gates | ver Evidencia | todos exit 0, generadores sin diff |

## A medias
### H1.S1.M6 — filas del plan premium que exigen dispositivo
- Qué anda: H6.S2.M3 (juez de pose con umbrales de partida), H6.S3.M8 (doble de cuadros en 3 niveles, dec5), H10.S2.M2 (contrato de captura/pose contra doble, 683/683 en dec6), H10.S2.M4 (arranque en frío bloquea; test en verde).
- Qué no anda: nada falla; faltan observaciones reales.
- Qué falta exactamente: H6.S2.M3 — 10 altas reales en teléfono (luz, lentes, barba) y tabla antes/después; H6.S3.M8 — `flutter run --profile` en Android de gama media; H10.S2.M2 — alta completa con cámara y escáner reales; H10.S2.M4 — candado con biometría (iPhone/Face ID de Pablo).
- Dónde quedó: sin cambios de código; la rama compila.

## Pendiente
Ninguno aparte de lo anterior.

## Evidencia
```text
flutter test test/goldens (apps/movil)            -> 00:… +440: All tests passed!
flutter test test/a11y test/unidad test/widget test/goldens (diseno_flutter) -> +522: All tests passed!
flutter test <suites móviles>                      -> +1555: All tests passed!
flutter analyze --no-pub                           -> No issues found!
scripts/verificar_criterios.py                     -> exit 0 (127 CU verificados, sin divergencias bóveda/código)
scripts/verificar_matriz_negativa.py               -> exit 0
scripts/catalogo_de_datos.py --escribir            -> 436 tablas; git status limpio
generar_ddl/semillas/gateway/compose/catalogo_operaciones -> exit 0; git status limpio
./gradlew spotlessApply                            -> exit 0, sin diff
./gradlew testBarrido (Postgres local 5433 con bd:aplicar) -> exit 0
```
Salidas completas en `evidencia/`.

## No cubierto
- Dispositivo físico, AVD, iPhone, cámara/biometría reales, rendimiento en gama media.
- `generar_errores.py` se invoca con archivo de salida; no se corrió (no hay uso en CI y no toca esta rama).
- `./gradlew verificar` completo y suites de servicios Java/Angular: sin cambios en esos ámbitos.

## Desvíos del plan
Hubo que instalar Flutter 3.44.8 y generar clientes Dart/tokens (no versionados) para poder correr cualquier prueba; el checkout inicial falló por un cambio fantasma de fin de línea en `gradlew.bat` (se guardó en stash local, sin impacto en la rama).

## Riesgos residuales
- El conflicto de `organismos_crear_grupo.dart` se resolvió quedándose con la partición de tren2; la de dec6 hacía lo mismo con otros nombres. La suite móvil completa y los goldens pasan, pero la equivalencia visual del paso de revisión no se comparó contra la versión de dec6.

## Decisiones y ambigüedades
- **A confirmar con Pablo:** runner canónico de goldens = Linux + Flutter 3.44.8 (macOS queda como contraste en CI).
