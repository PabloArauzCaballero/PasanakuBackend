# Reporte — intermitente de kong H6.S1.M10 en invitacion.e2e (5.ª vuelta)

> **AVANCE: 3 / 4 — 75,0 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/s5-kong-intermitente-20261225` (desde `dev` @383b5cdb)
- Peldaño de evidencia alcanzado: `TESTED` para la reproducción (sin rojo); la causa sigue en `UNKNOWN`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Se revisaron las 168 corridas de ci.yml posteriores al 2026-12-11. f5 se ejecutó completo en 22, incluidas las 2 de #960, y las 22 pasaron | `gh api repos/.../actions/runs/<id>/jobs` (pasos f5) | PASS: `evidencia/corridas-ci-post-1211.txt` |
| H1.S1.M2 | Repro local: «sin código» 200/200 con 4 workers y la CPU saturada; suite completa 44/44 con 2 workers | ver `evidencia/repro-local.txt` | PASS (sin rojo) |
| H1.S1.M4 | Filas H1.S1.M8 (dec3-cierres) y H1.S1.M6 (dec3-correcciones-c) actualizadas con las cuatro respuestas | `grep -c "2026-12-25 (s5" <dos PLAN.md>` → 1 y 1 | PASS |

## A medias
### H1.S1.M3 — causa demostrada y corrección
- Qué anda: el CI conserva y sube trace y reporte cuando el test falla (`retain-on-failure` en `apps/web/playwright.config.ts`, artifact `web-e2e-reporte` en ci.yml). No hubo ningún rojo desde 47517719090 (2026-12-05), ni en CI ni en local.
- Qué no anda: no está demostrada la causa de `page.screenshot: Protocol error (Page.captureScreenshot): Unable to capture screenshot` (primera captura tras `setViewportSize` tablet/dark, en `invitacion.e2e.ts:71`). Sin trace no se puede clasificar (80.4) entre TEST_BUG, PRODUCT_BUG y ENVIRONMENT.
- Qué falta exactamente: en el próximo rojo, `gh run download <id> -n web-e2e-reporte`, abrir el trace del test que falló, enunciar la causa y recién ahí corregir. Prohibido subir timeouts o agregar reintentos antes de eso (80.5.2/80.5.3).
- Dónde quedó: no se tocó código; solo docs en esta rama.

## Pendiente
ninguna

## Evidencia
```text
corridas ci.yml creadas >2026-12-11: 168 (22 success, 35 failure, 111 cancelled)
f5 en no canceladas: 14 success, 2 skipped · f5 en canceladas: 8 success, 15 skipped, 1 cancelled (cortado en el build)
rojos de Frontend: 49020795192 (movil test:front) · 49019545435 (backoffice test:a11y) — ninguno del e2e web
```
```text
$ yarn playwright test pruebas/e2e/invitacion.e2e.ts -g "sin código" --workers=4 --repeat-each=200 --retries=0 --trace on   (con 4 bucles de CPU)
  200 passed (2.5m)
$ yarn playwright test --workers=2 --retries=0
  44 passed (43.9s)
```
- Artifact de capturas: ninguno (sin cambio visual; las capturas de la corrida fueron al scratch y no se versionan).

## No cubierto
- No se reprodujo en el runner de GitHub ni en macOS: solo en el contenedor Linux de 4 núcleos.
- El arranque en frío del navegador en un runner nuevo solo quedó ejercitado en las 22 corridas de CI, no localmente.

## Desvíos del plan
- Para el build local se generaron `clientes/` con `./gradlew generateOpenApiClients` (no versionado). Un e2e reescribió `docs/trabajo/2026-10-08-endurecimiento-integral/evidencia/carril-E3/capturas-mock.jsonl`, que está fuera de alcance; se restauró con `git checkout`.

## Riesgos residuales
- El intermitente puede volver. Con trace disponible, su diagnóstico ya no depende de reproducirlo.

## Decisiones y ambigüedades
- Sin causa demostrada no se aplicó ningún arreglo (80.5.3). No hay ambigüedades que confirmar.
