# Plan — Implementar las filas sueltas de planes viejos

- Fecha: 2026-12-08 · Repos afectados: PasanakuBackend · Predecesor: ninguno
- Resultado observable: cada fila abierta de los planes fuera de las otras sesiones queda cerrada con evidencia, o declarada con las cuatro respuestas.
- Kill-test: `python3 .claude/hooks/plan_status.py --root .` sigue listando filas abiertas sin su causa escrita.

## Alcance
- IN: filas abiertas (sin cerrar) de los planes de `docs/trabajo` fuera de la lista de otras sesiones; el código mínimo que cada una exija.
- OUT: planes de otras sesiones; merge, push a dev/test/main, despliegues.
- Ambigüedades registradas: el cierre de PRs viejas se toma como superado por el estado actual de dev (confirmar con Pablo).

## H1 — Cerrar las filas sueltas
**CA:** Dado cada plan suelto, cuando se corre plan_status, entonces cada fila abierta tiene evidencia o motivo escrito.
**DoD:** `python3 .claude/hooks/plan_status.py --root .` pegado en `evidencia/`.
**Estado:** A MEDIAS (queda una fila sin cerrar)

### H1.S1 — Filas de CI, PR y estado
**CA:** Las filas de PR y CI quedan cerradas contra el estado real de dev.
**DoD:** consulta `gh api` pegada.
**Estado:** A MEDIAS (queda una fila sin cerrar)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | ci-verde H1.S3.M2: el job Frontend corre y pasa en el CI de dev | job Frontend con conclusión success | `gh api .../actions/runs/48082739625/jobs` | HECHO · `evidencia/ci-verde-frontend-dev.txt` (job Frontend y todos sus pasos en success) |
| H1.S1.M2 | alta-retomar H4.S1.M1: reescribir la celda que el script cuenta mal | plan_status la cuenta cerrada | `plan_status.py` | HECHO · plan_status ya cuenta la fila cerrada |
| H1.S1.M3 | estado-real H1.S3.M1 y cerrar-boveda-dev H1.S2.M2/M3 y rojos-de-dev H3.S1.M1/M2: PRs viejas contra dev actual | cada una cerrada con la ruta que la reemplaza | `git branch -r --contains` | HECHO · `evidencia/dev-ci-actual.txt`; filas cerradas o descartadas con la ruta que las reemplaza |

### H1.S2 — Código local ejecutable
**CA:** Lo que se puede correr aquí se corre.
**DoD:** salida del runner pegada.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | gu-f2 H1.S1.M1: test de cuenta de servicio vencida/revocada | test en verde | `./gradlew :servicios:identidad:test --tests *CU04CuentaDeServicioTest` | HECHO · `evidencia/gu-f2-m1-test.txt` (4 casos, 0 fallos) |
| H1.S2.M2 | gu-f2 H1.S1.M2: bóveda sin fallas | verificador sin fallas | `verificar_boveda` | HECHO · `evidencia/gu-f2-m2-boveda.txt` |
| H1.S2.M3 | gu-h H1.S1.M1: firma de release por variables | sin secretos falla con mensaje | revisión del gradle | HECHO (2026-12-09) — `flutter build apk --release` reales con Flutter 3.44.8 y Android SDK 37: SIN las cuatro variables falla con el mensaje «Build de release SIN firma: faltan APORTAYA_KEYSTORE_FILE, …» (exit 1, `evidencia/gu-h-m1-assemble-sin-secretos.txt`); CON una keystore sintética desechable construye `app-release.apk` (exit 0, `evidencia/gu-h-m1-assemble-con-secretos.txt`) firmada con ese certificado y no con el de depuración (`evidencia/gu-h-m1-apksigner.txt`). Maven Central respondió 429 varias veces: se reintentó hasta pasar. Credenciales de firma reales: de Pablo, no se tocaron |

### H1.S3 — Requieren dispositivo, TEST o decisión
**CA:** Cada una declara qué falta y de quién depende.
**DoD:** las cuatro respuestas en el REPORTE.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Filas de dispositivo, TEST y decisión de los demás planes | cada fila con su causa y su dueño | `plan_status.py` | HECHO · cada fila declara causa y dueño; ver REPORTE |
