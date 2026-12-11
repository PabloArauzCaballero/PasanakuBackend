> **AVANCE: 0 / 14 filas de mi lista cerradas — 0 %.** Ninguna fila cambió de estado: el emulador Android no llegó a arrancar en este entorno.

- Fecha: 2026-12-11 · Lote: dec11 lote16 (pruebas de dispositivo en emulador, D38) · Rama: claude/dec11-lote16-20261210 (sin cambios de código)
- Peldaño de evidencia alcanzado: UNKNOWN para todas las filas (no se ejercitó ningún camino en dispositivo).

## Completado
Ninguna.

## A medias
Las filas de la lista (H6.S2.M3, H6.S3.M8, H10.S2.M2, H10.S2.M4 de alta-atlas-sesion-premium; H1.S1.M4/M6/M8 de dec3-alta-atlas; H1.S1.M3/M4 de dec7-atlas; H1.S1.M6 de dec7-atlas-premium; H1.S1.M3 de dec4-atlas; H2.S2.M2 de dec3-atlas-campania; la fila de dec5-atlas) quedan **como estaban**. Sin cambios en sus PLAN.md.

## Pendiente
Todas las filas anteriores: ejecutar `apps/movil/integration_test/*` en un emulador con el backend entero y mirar las capturas.

## Evidencia (intentos, regla de «dos intentos»)
- Entorno: 4 vCPU, 15 GB RAM, **sin `/dev/kvm`**. `dl.google.com` está bloqueado por el proxy del entorno (HTTP 403 «no rule or network setting allows this host»), así que no se puede instalar el SDK/emulador/system-image con `sdkmanager`.
- Alternativa usada: imagen Docker `mirror.gcr.io/budtmo/docker-android:emulator_14.0` (Android 14, API 34, google_apis x86_64, AVD `samsung_galaxy_s10_14.0`, emulador 37.3.10). Descargada bien.
- Intento 1 (`EMULATOR_ADDITIONAL_ARGS="-accel off -no-window -gpu swiftshader_indirect"`): el proceso `device` del contenedor salió con código 1 al instante; no hubo proceso qemu.
- Intento 2 (a mano, `emulator -avd samsung_galaxy_s10_14.0 -accel off -no-window -gpu swiftshader_indirect`): el emulador responde `ERROR | Software CPU emulation (-accel off) is not supported. A hardware CPU accelerator is required (or set ANDROID_I_WANT_MY_TCG=yes ...)`. Con `ANDROID_I_WANT_MY_TCG=yes` arrancó por TCG, pero tras ~45 min `sys.boot_completed` seguía vacío y `init.svc.bootanim=running`: no llegó a Android arrancado. Se bajó el contenedor.

## No cubierto
Todo: ni backend entero, ni build de la app, ni pruebas en dispositivo. Tampoco rostro real, cámara física, iPhone/TestFlight ni rendimiento en gama media (lo que D38 ya declara fuera del emulador).

## Desvíos del plan
No se hizo el worktree de trabajo más allá de crearlo; no se tocó código ni PLAN.md de otras filas (regla de CERO FILAS NUEVAS).

## Riesgos residuales
Aun con emulador arrancado por TCG, compilar la app y correr integration_test sobre un Android emulado por software sería de muchas horas y poco fiable; además el build Gradle de Android necesita recursos de Google que pueden estar tras el mismo bloqueo.

## Decisiones y ambigüedades
- Qué lo destraba: (a) una sesión con `/dev/kvm` (runner con virtualización anidada) y acceso a `dl.google.com`, o (b) permitir `dl.google.com` en la política de red del entorno. Confirmar con Pablo cuál prefiere.
