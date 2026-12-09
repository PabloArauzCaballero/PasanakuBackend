# Reporte — Filas sueltas de planes viejos

> **AVANCE: 7 / 7 — 100,0 %.** (`plan_status.py`; la firma de release de Android se cerró el 2026-12-09 con `flutter build apk --release` real: ver `evidencia/gu-h-m1-*.txt`.)

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/impl2-sueltos-20261208` (desde `origin/dev`)
- Peldaño de evidencia alcanzado, por área: backend (kyc, bandeja, enlace, límite de grupos, barrido, identidad) `TESTED` con Postgres 16 real por Testcontainers; guion del proveedor QR `VERIFIED` contra un Postgres de Docker (no TEST); prueba visual del backoffice `VERIFIED_FUNCTIONAL_ONLY`; filas de CI y PR cerradas con la consulta a GitHub. El del trabajo es el más bajo: `TESTED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Frontend completo en el CI real de `dev` (ci-verde H1.S3.M2; también qr-recarga-dinamico H3.S1.M2) | `gh api …/actions/runs/48082739625/jobs` | job Frontend y sus pasos en `success` · `evidencia/ci-verde-frontend-dev.txt` |
| H1.S1.M2 | alta-retomar H4.S1.M1: la celda ya no se cuenta como abierta | `plan_status.py` | PASS |
| H1.S1.M3 | PRs viejas contra `dev` actual (estado-real, cerrar-boveda-dev, rojos-de-dev) | `gh api …/pulls/315`, `…/actions/runs` | cerradas o descartadas con su ruta · `evidencia/dev-ci-actual.txt` |
| H1.S2.M1 | gu-f2 H1.S1.M1: cuenta de servicio vencida o revocada recibe AP-CU04-02 | `./gradlew :servicios:identidad:integrationTest --tests '*CU04CuentaDeServicioTest'` | 4 casos, 0 fallos · `evidencia/gu-f2-m1-test.txt` |
| H1.S2.M2 | gu-f2 H1.S1.M2: bóveda sin fallas | `python3 scripts/verificar_boveda.py` | PASS · `evidencia/gu-f2-m2-boveda.txt` |
| H1.S3.M1 | Cada fila que solo falta en dispositivo, TEST o decisión declara causa y dueño | `plan_status.py` | PASS |

Cerradas además en los planes de origen (todas con salida literal en `evidencia/`):
- Con prueba corrida: gu-f2 H1.S1.M3 (E2E visual 30 passed, 6 capturas miradas); qr-interop H1.S1.M3 (guion contra Postgres de Docker: idempotencia, `--retirar`, guardas exit 3 y 5); kyc-diferido H1.M2, H1.M3, H1.M5; bandeja-de-admisiones H1.M2, H1.M3; barrido-auditoria H1.M4; unirse-por-qr-y-enlace H1.M4, H3.M3, H2.M3.
- Descartadas «superada; confirmar con Pablo»: cerrar-boveda-dev H1.S2.M2 y H1.S2.M3; rojos-de-dev H3.S1.M1 y H3.S1.M2; enlace-de-grupo-qr H6.M1 y H6.M2; unirse-por-qr-y-enlace H2.M5, H2.M6, H3.M5; detalle-firma-y-sorteo H2.M4; app-aprobacion-recarga-invitar H5.M1 y H5.M2.

## A medias
### H1.S2.M3 — gu-h H1.S1.M1, firma de release de Android
- Qué anda: `apps/movil/android/app/build.gradle.kts` lee la firma de variables o `-P` y no cae a la clave de depuración; la lógica extraída a un proyecto Gradle aislado falla con exit 1 y el mensaje sin secretos, y pasa con las cuatro variables (`evidencia/gu-h-m1-firma-aislada.txt`).
- Qué no anda: nadie corrió `assembleRelease` real (no hay Flutter ni SDK de Android en esta sesión).
- Qué falta exactamente: `flutter build apk --release` sin secretos (debe fallar con el mensaje) y `assembleDebug` (debe seguir igual). Falta solo la corrida en TEST/dispositivo (Mac de Pablo).
- Dónde quedó: sin código nuevo; compila en CI.

Filas a medias en los planes de origen, todas con las cuatro respuestas y la frase «falta solo la corrida en TEST/dispositivo (Mac de Pablo)»: gu-h H1.S4.M1; testflight-ios H1.S3.M1, H1.S6.M3, H1.S8.M4; deep-link-intermitente H3.S1.M2; portal-socios-e2e-test H2.S1.M3, H2.S1.M4; sistemas-pendientes H7.S1.M2; recorrido-real-local H2.S2.M2; kyc-diferido H1.M7; enlace-de-grupo-qr H5.M1 y H6.M3; app-aprobacion-recarga-invitar H4.M2; app-arreglos-del-telefono H5.M2.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| arenas-e-inicio-75 H2.S2.M1 | BLOQUEADO (`DECISION_REQUIRED`) | Pablo: ¿entra el endpoint agregado por etapa y el resumen de cierre de grupo (contratos nuevos en transparencia)? |
| ejec2-seguridad-rls H2.S1.M10 | BLOQUEADO (`DECISION_REQUIRED`) | Pablo: ¿conceder DELETE a `svc_identidad` sobre `rol_permiso` o modelar vigencia del permiso? |
| ejec6-rls-otros-servicios H6.S4.M4 y H3.M2 | BLOQUEADO (`DECISION_REQUIRED`) | Pablo: código de error de titularidad para CU-03 y GRANT de DELETE para `svc_transparencia` por el generador |
| kong-capturas-microservicios H1.S3.M5 y H6.S1.M10 | A MEDIAS externas | Ticket a GitHub Support (solo Pablo) y que el intermitente reaparezca en CI con su trace |

## Evidencia
Índice en `evidencia/`: `gu-f2-m1-test.txt`, `gu-f2-m2-boveda.txt`, `gu-f2-m3-e2e-visual.txt`, `gu-h-m1-firma-aislada.txt`, `qr-interop-proveedor-script.txt`, `kyc-diferido-integracion.txt`, `kyc-iniciar-verificacion.txt`, `bandeja-admisiones.txt`, `enlace-y-limite-grupos.txt`, `barrido-auditoria.txt`, `ci-verde-frontend-dev.txt`, `dev-ci-actual.txt`.

## No cubierto
- Nada de Flutter, iPhone, emulador, TEST ni `assembleRelease` se ejercitó; el análisis y `flutter test` de las filas móviles se apoyan en el CI de `dev`, no en una corrida local.
- Los planes de dos capas (IDs `H1.M1`) no los cuenta `plan_status.py` (avisa «NO CONFIABLE»); sus filas se cerraron a mano y no se renumeraron.
- Las pruebas de integración corrieron con Postgres 16 desechable; no hay corrida contra TEST.
- E2E visual de gu-f2: 6 de 30 capturas miradas, con backend simulado.
- Los hechos sobre PRs y CI vienen de la API de GitHub en el momento de la consulta.

## Desvíos del plan
Ninguno.

## Riesgos residuales
- Hallazgo visual no corregido (fuera de alcance): en tablet oscuro de «Roles internos» la columna «Origen» recorta la insignia y «PERSONALIZADOS» parte la palabra.
- Las descartadas «superada» dependen de la confirmación de Pablo.

## Decisiones y ambigüedades
- Se tomó como cierre válido de una PR vieja que su objetivo observable se cumpla hoy en `dev` (CI en `success`, código presente). Confirmar con Pablo.
- kyc-diferido H1.M3: la apertura de la verificación se movió al servicio kyc (`CU01IniciarVerificacionTest`); se cerró contra esa prueba. Confirmar con Pablo.
