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
**Estado:** EN CURSO

### H1.S1 — Filas de CI, PR y estado
**CA:** Las filas de PR y CI quedan cerradas contra el estado real de dev.
**DoD:** consulta `gh api` pegada.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | ci-verde H1.S3.M2: el job Frontend corre y pasa en el CI de dev | job Frontend con conclusión success | `gh api .../actions/runs/48082739625/jobs` | TODO |
| H1.S1.M2 | alta-retomar H4.S1.M1: reescribir la celda que el script cuenta mal | plan_status la cuenta cerrada | `plan_status.py` | TODO |
| H1.S1.M3 | estado-real H1.S3.M1 y cerrar-boveda-dev H1.S2.M2/M3 y rojos-de-dev H3.S1.M1/M2: PRs viejas contra dev actual | cada una cerrada con la ruta que la reemplaza | `git branch -r --contains` | TODO |

### H1.S2 — Código local ejecutable
**CA:** Lo que se puede correr aquí se corre.
**DoD:** salida del runner pegada.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | gu-f2 H1.S1.M1: test de cuenta de servicio vencida/revocada | test en verde | `./gradlew :servicios:identidad:test --tests *CU04CuentaDeServicioTest` | TODO |
| H1.S2.M2 | gu-f2 H1.S1.M2: bóveda sin fallas | verificador sin fallas | `verificar_boveda` | TODO |
| H1.S2.M3 | gu-h H1.S1.M1: firma de release por variables | sin secretos falla con mensaje | revisión del gradle | TODO |

### H1.S3 — Requieren dispositivo, TEST o decisión
**CA:** Cada una declara qué falta y de quién depende.
**DoD:** las cuatro respuestas en el REPORTE.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Filas de dispositivo, TEST y decisión de los demás planes | cada fila con su causa y su dueño | `plan_status.py` | TODO |
