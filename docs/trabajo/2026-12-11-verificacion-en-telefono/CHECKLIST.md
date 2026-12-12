# Verificación en el teléfono — lo que hace Pablo

Un comando corre todo en orden contra TEST y escribe la evidencia en `evidencia/<plan>__<fila>.txt` (PASS/FAIL literal).
Las capturas quedan **fuera del repo**, en `~/aportaya-capturas-telefono/2026-12-11/`. El script **no marca nada HECHO**:
cada fila se cierra a mano en su `PLAN.md` mirando su archivo de evidencia.

## Antes (una sola vez, en la compu)
1. Tener `flutter` 3.44.8, `adb` (Android) o Xcode (iPhone), y acceso `ssh` a TEST (las credenciales sintéticas salen de ahí y no se imprimen).
2. En la raíz del repo: `git checkout claude/dec11-lote15-20261211` y `cd apps/movil && bash scripts/generar-clientes.sh && flutter pub get`.

## Android
3. Enchufá el teléfono, activá «Depuración USB», aceptá el aviso. Sacá el ID: `adb devices`.
4. Desactivá el bloqueo automático de pantalla (la prueba espera minutos). Dejá el teléfono desbloqueado.
5. Corré: `scripts/verificar_en_telefono.sh android <ID>`.

## iPhone
3. Enchufá el iPhone, «Confiar en esta computadora», activá el Modo desarrollador. ID: `flutter devices`.
4. Mac y iPhone en la misma red wifi. Averiguá la IP de la Mac: `ipconfig getifaddr en0`.
5. Corré: `PUENTE_IP=<ip-de-la-Mac> scripts/verificar_en_telefono.sh ios <ID>`.

## Mientras corre (las dos plataformas)
6. Mirá la pantalla del teléfono: cuando sale el cuadro **«Paso con las manos»** hacé lo que dice y tocá **«Listo, lo hice»** (o **«No pude»**). Sin respuesta en 5 min cuenta como FAIL.
7. Orden de lo que vas a ver: arranque → rendimiento → recarga → candado (incluye 30 s, 70 s y 5 min quieta) → PIN del sistema → visor de QR (tené un QR de grupo de PRUEBA en otro teléfono) → enlace de grupo → deep link 5/5 → compartir (Android) → Face ID (iPhone) → galería (abrí el enlace que te pasó Claude) → alta con cámara → 10 altas de pose.
8. Podés correr solo una: `scripts/verificar_en_telefono.sh android <ID> t04_candado_test.dart`.

## Al terminar
9. Leé `docs/trabajo/2026-12-11-verificacion-en-telefono/evidencia/_RESUMEN.txt`: una línea PASS/FAIL por fila.
10. Para cada fila en PASS: abrí su `.txt`, mirá las capturas, y recién ahí pasala a HECHO en su `PLAN.md`. Las FAIL quedan A MEDIAS con el motivo del `.txt`.
