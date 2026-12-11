> **AVANCE: 0 / 1 — 0,0 %.** (H1.S2.M2 queda A MEDIAS por diseño: la corrida final la hace la Mac.)

# Reporte — dec11 lote21 (login en profile, Android)

- Fecha: 2026-12-11 · Peldaño: WRITTEN + TESTED (unitarios) · Rama: claude/dec11-lote21-20261211

## Completado
ninguno

## A medias
### H1.S2.M2 — login en profile en el emulador
- Qué anda: hipótesis 1–5 descartadas por código con archivo:línea (nota de la fila). Diagnóstico visible en profile; `CAPTURAS_PERMITIDAS` solo fuera de release. `flutter test test/unidad/proteccion_pantalla_android_test.dart test/unidad/diagnostico_api_test.dart` → `All tests passed!` (7 pruebas).
- Qué no anda: causa del login en profile no demostrada; no hay SDK de Android (dl.google.com bloqueado) ni emulador, así que no se armó el APK ni se leyó el manifiesto fusionado.
- Qué falta exactamente: en la Mac, `scripts/verificar_en_telefono.sh android <id> t05_rendimiento_test.dart` y leer `PASO|login-sin-billetera` y `API rechazo`; arreglar según eso.
- Dónde quedó: rama claude/dec11-lote21-20261211; el código de las pruebas unitarias compila; el analizador de la app falla en el entorno por clientes OpenAPI sin generar (preexistente).

## Pendiente
ninguno

## Evidencia
Salida de flutter test citada arriba. Gates del repo (testBarrido, etc.) no corridos en la nube.

## No cubierto
Build profile, manifiesto fusionado, corrida en emulador, gates de PR.

## Desvíos del plan
ninguno

## Riesgos residuales
Cambio de comportamiento solo en logs de profile y en un define de prueba.

## Decisiones y ambigüedades
Nombre del define `CAPTURAS_PERMITIDAS`: supuesto a confirmar con Pablo.
