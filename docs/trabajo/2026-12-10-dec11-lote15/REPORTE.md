> **AVANCE: 0 / 0 — 0,0 %.** Este lote no tiene filas propias que cerrar: construye el arnés para que Pablo cierre ~22 filas de dispositivo con un comando. Ninguna fila de dispositivo se marcó HECHO.

# Reporte — dec11 lote15: verificación en teléfono con un comando

- Fecha: 2026-12-11 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec11-lote15-20261211` (desde `origin/pablo/tren10-20261211`)
- Peldaño de evidencia (regla 30): arnés en **RUNS** (analyze en verde; la prueba t01 arrancó en `flutter-tester` y emitió sus líneas). Nada se ejecutó en un teléfono real: **no hay VERIFIED de ninguna fila**.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| entregable 1 | 13 pruebas `apps/movil/integration_test/telefono/t01…t13` + `_telefono.dart` (pasos con manos con confirmación en pantalla, capturas, tiempos de cuadros) | `flutter analyze` | «No issues found» (`evidencia/flutter-analyze.txt`) |
| entregable 2 | `scripts/verificar_en_telefono.sh <android\|ios> <id>` + `scripts/puente_telefono.py` (credenciales sintéticas solo en memoria, capturas fuera del repo, evidencia por fila con enmascarado) | ensayo con dobles | `evidencia/ensayo-del-script-sin-telefono.txt` |
| entregable 3 | `docs/trabajo/2026-12-11-verificacion-en-telefono/CHECKLIST.md` (10 pasos) | — | leído |

## A medias
### Verificación real en teléfono (las ~22 filas)
- Qué anda: las pruebas compilan y analizan limpio; t01 arrancó en `flutter-tester` y emitió `FILA|…`; el script produce PASS/FAIL por fila con los tres niveles ensayados contra dobles.
- Qué no anda / no se ejercitó: **nada se corrió en Android ni iPhone**. Los pasos con manos, cámara, Face ID, QR y rendimiento están sin observar. Sin puente la prueba da FAIL (verificado), no PASS.
- Qué falta exactamente: que Pablo corra el CHECKLIST con el teléfono; revisar capturas; cerrar cada fila en su PLAN.md.
- Dónde quedó: compila y analiza; rama arriba mencionada.

### `flutter test` del resto
- Resultado literal: `+2373 ~1 -44: Some tests failed.` (`evidencia/flutter-test.txt`). Los 44 fallos están en pruebas que **no toqué** (goldens `dec11_retiro_segundo_factor`, `h5_recarga_qr`, `mi_cuenta_de_cobro_test`, `cobro_de_recarga_test`); mi diff solo agrega archivos en `integration_test/telefono/` y `scripts/`. Clasificación sin reproducir en la base limpia: no confirmada (¿ENVIRONMENT, p. ej. fuentes/Linux?). Queda anotado, no arreglado (regla 00 §3).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| filas de dispositivo (ver mapa) | A MEDIAS en sus planes, sin cambio | Pablo con el teléfono |
| kyc-diferido H1.M7 | sin cambio: es un `curl` contra TEST, no una prueba de teléfono | despliegue/credenciales de TEST |
| dec4-recarga-tanda2 H3.S1.M2 | sin cambio: stack, no teléfono | stack vivo |

## Mapa fila → prueba
- t01: testflight H1.S3.M1, H1.S6.M3, H1.S8.M4 (debug + release) · t02: alta-atlas-sesion-premium H10.S2.M2, dec3-alta-atlas H1.S1.M4, dec7-atlas H1.S1.M3, dec4-atlas H1.S1.M3, rediseno-bancario H6.S3.M5
- t03: alta-atlas H6.S2.M3, dec7-atlas-premium H1.S1.M6 · t04: H10.S2.M4, dec3-alta-atlas H1.S1.M6, rediseno H6.S4.M6 · t05 (profile): H6.S3.M8, rediseno H5.S3.M1, dec3-alta-atlas H1.S1.M8, dec6 H1.S1.M7, dec7-atlas H1.S1.M4
- t06: rediseno H6.S2.M10, enlace H6.M3 · t07: deep-link H3.S1.M2 · t08: face-id H1.S1.M4 · t09: rediseno H9.S1.M1, dec5 H1.S1.M8, dec6 H1.S1.M8 · t10: dec4-recarga H3.S1.M3, dec3-atlas-campania H2.S2.M2 · t11: enlace H5.M1, H6.M3 · t12: app-aprobacion H4.M2 · t13: app-arreglos H5.M2

## No cubierto
Todo lo que exige el dispositivo (ver A medias). El «arranque en frío» de t04/t08 es un remontaje del árbol dentro del proceso (cerrar el proceso mataría la prueba), declarado en la evidencia. t09 y la mitad de t02/t03 son instrucciones con confirmación, no observación automática.

## Desvíos del plan
La instrucción pedía `docs/trabajo/<fecha>-verificacion-en-telefono/` y a la vez cero carpetas nuevas: se creó solo esa (CHECKLIST + evidencia futura) y esta de reporte.

## Riesgos residuales
Un PASS de t0x significa que la persona confirmó y la app no falló, no que el CA esté demostrado: por eso el script no marca HECHO. Umbral de rendimiento (≤5 % cuadros lentos) es un supuesto a confirmar con Pablo. `idevicescreenshot` es necesario para capturas en iPhone; sin él la marca `CAPTURA|` queda en el log sin imagen.

## Decisiones y ambigüedades
Umbral de cuadros lentos (supuesto, confirmar con Pablo). Exclusión de Face ID en Android y de compartir/PIN en iOS (supuesto: no aplican).
