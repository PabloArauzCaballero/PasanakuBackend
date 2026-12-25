# Plan — S1: cerrar filas de CI y de planes que dependían de #960

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (solo `docs/trabajo/`; `.github/workflows` y `despliegue/` solo si el diagnóstico lo exige) · Predecesor: `2026-12-25-merge-y-relanzamiento` (rama `claude/nice-cerf-mgl6z8`, reparto S1)
- Resultado observable: cada fila asignada a S1 queda en HECHO con salida de GitHub pegada, o en A MEDIAS / BLOQUEADO con la causa nombrada; los rojos de dependabot a `main` y del espejo frontend tienen su causa por check.
- Kill-test: una fila del lote sigue `EN CURSO`/`TODO` sin causa, o un estado HECHO no tiene check-run/log citado en `evidencia/`.

## Alcance
- IN: filas de `2026-12-16-ci-verde-para-mergear` (H1.S4.M1, H1.S1.M3, H2.S1.M1 registro, H2.S1.M2, H2.S1.M3); `l6` H1.S1.M4; `l5` H1.S5.M1; `l8` H3.S1.M9; `l7` H4.S1.M5; `cierre-backoffice` H1.S1.M3, H1.S1.M4, anotaciones H2.S1.M1–M3 y H3.S1.M1; encabezados de `dec4-backoffice` y `dec6-corr-h12`.
- OUT: `servicios/`, `apps/`; mergear o cerrar PRs; promover a `test`; otros planes.
- Ambigüedades: el artifact de capturas indicado por la orquestadora (run 49421306418, artifact 16827426369) es de un run **cancelado** de otra rama (`codex/backoffice-cierre-20261213`); el run verde del HEAD de #960 es 49915618003 (artifact `backoffice-capturas-…` 17058429652). Supuesto: se cita el del run verde y se menciona el otro. Confirmar con la orquestadora.

## H1 — Filas de S1 con estado honesto
**CA:** Dado el lote S1, cuando termina el turno, entonces cada fila tiene estado de la regla 20 respaldado por salida de GitHub o comando.
**DoD:** `python3 .claude/hooks/plan_status.py` sobre los planes tocados, pegado en `evidencia/`.
**Estado:** HECHO (`evidencia/plan-status.txt`)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Check-runs del HEAD de #960 y del merge en dev registrados | evidencia con conclusión por check | `gh api commits/<sha>/check-runs` → `evidencia/960-check-runs.txt` | HECHO (`evidencia/960-check-runs.txt`: c7b05dd0 18 success + 2 skipped; a8866b7a cancelled; 383b5cdb solo impacto) |
| H1.S1.M2 | Filas de `ci-verde-para-mergear` actualizadas (H1.S4.M1, H1.S1.M3, H2.S1.M1) | ninguna EN CURSO sin causa | diff del PLAN + `plan_status.py` | HECHO (`evidencia/plan-status.txt`: ci-verde 10/11, H2.S1.M1 BLOQUEADO por decisión) |
| H1.S1.M3 | Diagnóstico dependabot a main #957, #963, #964, #965 | causa por check rojo con log citado | `evidencia/dependabot-main.txt` | HECHO (`evidencia/dependabot-main.txt`: main 38e5fe97 roja sola; buildSrc :42 con openapi-generator 7.28.0) |
| H1.S1.M4 | Diagnóstico dependabot espejo PasanakuFrontend #64, #70, #72, #73 | causa por check rojo con log citado | `evidencia/dependabot-frontend.txt` | HECHO (`evidencia/dependabot-frontend.txt`: 12/12 rojos sin arrancar por facturación de la cuenta) |
| H1.S2.M1 | Filas l6/l5/l8/l7 cerradas o A MEDIAS con evidencia del CI de #960 | estado con job/artifact citado | `evidencia/filas-l5-l8.txt` | HECHO (`evidencia/filas-l5-l8.txt`: l6 4/4, l5 9/9, l8 M9 A MEDIAS 6/8 capturas, l7 M5 BLOQUEADO con causa precisada) |
| H1.S2.M2 | `cierre-backoffice` H1.S1.M3/M4 cerradas; H2/H3 anotadas | estados coinciden con GitHub | `evidencia/cierre-backoffice.txt` | HECHO (`evidencia/cierre-backoffice.txt`: 15/15 PR citados mergeados, 0 «en revisión») |
| H1.S2.M3 | Encabezados de dec4-backoffice y dec6-corr-h12 | encabezado coincide con `plan_status.py` | `evidencia/encabezados.txt` | HECHO (`evidencia/encabezados.txt`: 10/10 y 11/11) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El espejo PasanakuFrontend no es alcanzable desde la sesión | H1.S1.M4 sin logs | `add_repo` lectura; si falla, BLOQUEADO con la causa |
| Logs de runs viejos expirados | sin causa citable | re-leer anotaciones de check-runs |
