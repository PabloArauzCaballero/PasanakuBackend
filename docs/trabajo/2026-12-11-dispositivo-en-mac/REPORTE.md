# Reporte — Filas de dispositivo en el simulador y el emulador de la Mac (D38)

> **AVANCE: 5 / 6 — 83,3 %.** (Global del repo: 4016 / 4050 — 99,2 %, sin las 9 filas EXT.)

- Fecha: 2026-12-11 · Plan: [PLAN.md](./PLAN.md) · Rama: `pablo/tren11-20261211` (PR #930 a dev)
- Peldaño de evidencia: candado y splash `VERIFIED` en simulador iOS y AVD Android (D38); rendimiento `RUNS` (debug), no `TESTED` en profile.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Los pasos manuales de las pruebas de teléfono se confirman por el puente (`/manos`) además del botón | `puente_telefono.py` + `curl /manos` | PASS · `evidencia/H1S1M1-puente-manos.txt` |
| H1.S1.M2 | Salida `FILA/MANOS` al momento, diálogo cerrado por el puente aunque el candado lo tape, filas compartidas heredan fallos | t04 en simulador | PASS · `evidencia/candado-y-splash-D38.txt` |
| H1.S2.M1 | t04 candado: frío con sesión, desbloqueo Face ID, 30 s sin candado, 70 s con candado, 5 min quieta con candado; además arranque en frío nativo (proceso nuevo) | `scripts/verificar_en_telefono.sh ios <udid> t04_candado_test.dart` | PASS en las 3 filas · `evidencia/candado-y-splash-D38.txt` |
| H1.S3.M1 | Splash nativo con marca (antes: blanco por defecto) en iOS y Android, claro y oscuro | `xcrun simctl launch --wait-for-debugger` + screencap; `flutter build apk --debug` | PASS · `evidencia/candado-y-splash-D38.txt` |

Filas de otros planes cerradas con esta evidencia (D38): alta-atlas-sesion-premium H10.S2.M4, dec3-alta-atlas H1.S1.M6, rediseno-bancario H6.S4.M6.
Filas que `plan_status` leía mal y ya estaban cerradas por su evidencia: tableros-por-rol H6.S3.M4 (lote 12) y dec3-cierres-2 H1.S1.M3.

## A medias

### H1.S2.M2 — t05 rendimiento
- Qué anda: el script corre profile y release con `flutter drive` (antes no arrancaban en ningún equipo, `flutter test` no admite `--profile`); en debug t05 entra y mide cuadros en el AVD.
- Qué no anda: en profile sobre el AVD el login no llega a la billetera en 40 s; en debug sí. Red verificada (ping y TCP 443 al host de TEST). Las capturas de Android salen negras por la protección de pantalla de la app.
- Qué falta exactamente: el log de red de la app en profile para ver dónde se traba el login, y una corrida en un Android de gama media real (D38 no cubre rendimiento).
- Dónde quedó: `scripts/verificar_en_telefono.sh`, `apps/movil/test_driver/telefono.dart`, compila; las 5 filas de rendimiento siguen A MEDIAS.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Alta Atlas, umbrales de pose (t02, t03) | A MEDIAS en sus planes | Cara real ante la cámara: el simulador iOS no tiene cámara y la escena virtual del AVD no tiene rostro |
| Visor QR (t06) | A MEDIAS | QR real ante la cámara |
| Galería final (t09) | A MEDIAS | Abrir el enlace privado con la sesión de Pablo en su teléfono |
| TestFlight H1.S3.M1, H1.S8.M4 | A MEDIAS | iPhone físico de Pablo (GUIA-PABLO.md) |
| Intermitente `invitacion.e2e` (3 filas) | A MEDIAS | Un rojo real con trace; sin causa no hay arreglo (80.5) |

## Evidencia
- `evidencia/H1S1M1-puente-manos.txt`
- `evidencia/candado-y-splash-D38.txt`
- `../2026-12-11-verificacion-en-telefono/evidencia/*.txt` (salida literal por fila de t04)
- Capturas fuera del repo (muestran la billetera de la cuenta sintética de TEST): carpeta de capturas del simulador en la Mac.

## No cubierto
- Rostro real y Face ID de un iPhone físico; build de release en TestFlight; rendimiento en gama media.
- Splash de Android 11 o anterior (`launch_background.xml`): compila, no se vio en un dispositivo con esa versión.

## Desvíos del plan
- t04 necesitó 9 corridas. Causas, todas corregidas: tokens y clientes sin generar en el worktree; el runner de iOS apaga los simuladores al terminar cada job; llavero con sesión previa; error de conteo en el operador; salida con buffer; el candado tapaba el diálogo.
- El splash con marca no estaba en el plan: apareció al verificar H6.S4.M6 y se agregó como H1.S3.M1.
- El isotipo de Android se movió de `drawable-*` a `mipmap-*` porque el control «sin capturas» del CI solo admite imágenes de la app en `mipmap-*`.

## Riesgos residuales
- El runner self-hosted de iOS en la Mac tumba CoreSimulatorService al terminar cada job: cualquier prueba larga en simulador muere si coincide (anotado en memoria).
- La fila H6.S3.M4 de tableros se cerró con el supuesto de que el tablero mide el día actual; sigue pendiente de confirmar con Pablo (lo dejó escrito el lote 12).

## Decisiones y ambigüedades
- D38 aplicada: simulador y emulador cuentan para filas de dispositivo; cada cierre declara dispositivo y lo no cubierto.
- t05: a la pregunta «¿es gama media?» se respondió «no» (emulador). No se cerró ninguna fila de rendimiento.
