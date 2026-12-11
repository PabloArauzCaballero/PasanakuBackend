> **AVANCE: 0 / 12 — 0,0 %.** (Ninguna fila cerrada: BLOQUEADO por entorno, ver abajo.)

- Fecha: 2026-12-11 · Plan: [PLAN.md](./PLAN.md) · Rama: claude/dec11-lote17-20261210
- Peldaño de evidencia alcanzado: DISCOVERED (entorno); sin código tocado.

## Completado
ninguna

## A medias
ninguna (no se editó ninguna fila: ninguna prueba de dispositivo llegó a ejecutarse)

## Pendiente / BLOQUEADO — las 12 filas del lote quedan como estaban
H5.S3.M1, H6.S2.M10, H6.S3.M5, H6.S4.M6, H9.S1.M1 (rediseno-bancario); H5.M1, H6.M3 (enlace-de-grupo-qr);
H4.M2 (app-aprobacion-recarga); H5.M2 (arreglos-del-telefono); H1.M7 (kyc-diferido);
H1.S1.M8 (dec5-rediseno); H1.S1.M7, H1.S1.M8 (dec6, espejos).
Qué bloqueó (con evidencia en `evidencia/entorno.txt`):
1. Sin `/dev/kvm`. `-accel off` es rechazado por el emulador; forzando TCG (`ANDROID_I_WANT_MY_TCG=yes`) el emulador queda en `bootanim running` pasados 25 min (dos intentos, como pide el lote).
2. La nube bloquea `dl.google.com` (y `maven.google.com` redirige allí): no se puede resolver el Android Gradle Plugin 9.0.1 ni las plataformas android-36/37 que exige `compileSdk = 37`, así que `flutter build apk` falla antes de compilar. Sin APK no hay `integration_test` en emulador.
Qué lo destraba: una máquina con KVM y acceso a dl.google.com (el Mac de Pablo, o un runner con virtualización anidada), donde correr `flutter test integration_test/<x>.dart -d emulator-5554` según el LEEME del lote. Alternativa: habilitar `dl.google.com` en la política de red del entorno y un host con KVM.

## Evidencia
`evidencia/entorno.txt`.

## No cubierto
Todo: ninguna prueba de dispositivo, captura ni galería se ejecutó. No se hizo ningún doble: estas filas exigen el dispositivo (D38), no un contrato simulable (regla 65 no aplica a hardware/runtime ausente).

## Desvíos del plan
Ninguno de código. No se editó ningún PLAN ajeno.

## Riesgos residuales
Las filas siguen abiertas; Pablo debe correr el lote en un host con KVM.

## Decisiones y ambigüedades
Ninguna nueva. Procesos: el contenedor del emulador y dockerd que lancé quedaron detenidos.
