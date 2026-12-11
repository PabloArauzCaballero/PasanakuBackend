# Reporte — dec11 lote20 · intermitente de `invitacion.e2e` (H6.S1.M10 / H1.S1.M8 / H1.S1.M6)

> **AVANCE: 0 / 3 — 0,0 %.** (las tres filas siguen A MEDIAS: no apareció causa demostrable; la fila origen es H6.S1.M10 y las otras dos son sus espejos)

- Fecha: 2026-12-11 · Rama: claude/dec11-lote20-20261211 · Peldaño: DISCOVERED (sin cambio de código)

## Completado
Ninguna.

## A medias
### H6.S1.M10 (origen) · H1.S1.M8 y H1.S1.M6 (espejos)
- Qué anda: se revisó toda la historia de CI disponible. 149 corridas fallidas de `ci.yml` (148 desde 2026-12-05T17:12Z + la original 47517719090): el único rojo de `invitacion.e2e` es el original (`invitacion.e2e.ts:71`, «sin código», `Page.captureScreenshot: Unable to capture screenshot`, 1.ª captura tras `setViewportSize` tablet/dark, 2 workers, en paralelo con `f2-saldos-y-estados:64` de 13,8 s). Ninguna otra corrida lo repite; en las demás el spec sale verde. Con el trace/reporte ya habilitado en el CI (retain-on-failure + upload-artifact) no ha vuelto a fallar.
- Qué no anda: la causa no está demostrada. Ese rojo no tiene trace (se corrió antes de habilitarlo) y no se reproduce: en este sandbox con las condiciones del CI (build SSR en frío, 4 vCPU, `CI=1` → 2 workers, `--retries=0 --trace on`) la suite completa pasó 9/9 (36 passed cada una), 8 de ellas con 3 bucles de CPU competidores. Además lote14: 500 corridas sin rojo.
- Qué falta exactamente: un trace de un rojo real. Cuando el CI vuelva a fallar, bajar `web-e2e-reporte` (`gh run download <id> -n web-e2e-reporte`) y analizar el orden de eventos. No se aplica barrera de `requestAnimationFrame` ni retry/timeout: sería arreglo sin causa (80.5.3).
- Dónde quedó: sin código tocado; solo evidencia en `evidencia/`.

## Pendiente
Ninguna adicional.

## Evidencia
`evidencia/corridas-revisadas.txt`, `evidencia/rojo-real-47517719090.txt`, `evidencia/repro-ci-workers2.txt`.

## No cubierto
Shard del CI y otros runners (no hay en `ci.yml`); GPU/memoria del runner de GitHub (no reproducible aquí).

## Desvíos del plan
Sin PLAN propio (regla de la tanda). Instalé yarn 4.18 vía npm porque corepack no alcanza repo.yarnpkg.com desde el sandbox.

## Riesgos residuales
El intermitente puede volver sin traza útil si el artifact falla al subir.

## Decisiones y ambigüedades
Ninguna.
