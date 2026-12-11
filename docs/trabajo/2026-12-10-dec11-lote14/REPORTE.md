> **AVANCE: 0 / 3 — 0,0 %.**

- Fecha: 2026-12-11 · Plan: [PLAN.md](./PLAN.md) · Rama: claude/dec11-lote14-20261210
- Peldaño de evidencia alcanzado: `TESTED` (la reproducción no ocurrió; no hay arreglo que verificar)

## Completado
Ninguna.

## A medias
### H6.S1.M10 (y espejos H1.S1.M8, H1.S1.M6) — intermitente `invitacion.e2e.ts:71`
- Qué anda: reproducción bajo carga, 0 fallos. 300/300 (`--workers=4 --repeat-each=60 --trace on --retries=0`, 6 bucles de CPU sobre `taskset -c 0,1`) y 200/200 del test de la línea 71 (`-g 'sin código'`, 6 workers, 8 bucles de CPU, `taskset -c 0,1`). Salidas en `evidencia/`.
- Qué no anda: la causa sigue sin demostrarse. No hay trace de un fallo; el único registro es el de CI (corrida 47517719090, `Protocol error (Page.captureScreenshot)` tras `setViewportSize`).
- Qué falta exactamente: un trace de un fallo real. Comando para el runner de GitHub (o para quien lo reproduzca en Mac): `yarn --cwd apps/web playwright test pruebas/e2e/invitacion.e2e.ts --workers=2 --repeat-each=100 --trace on --retries=0` y adjuntar el trace del primer rojo. Se evitó el arreglo especulativo: sin causa demostrada, un cambio sería subir timeouts o reintentar, prohibido por la regla 80.5.
- Dónde quedó: sin cambios de código en el producto ni en la prueba; solo documentación.

## Pendiente
Ninguna.

## Evidencia
`evidencia/H6S1M10-300-bajo-carga.txt`, `evidencia/H6S1M10-200-bajo-carga.txt`, `evidencia/comando-200.txt`.

## No cubierto
CI de GitHub (runner real), Chromium del CI, Mac. El contenedor tiene Chromium `/opt/pw-browsers` v1243.

## Desvíos del plan
Yarn 4 instalado desde `@yarnpkg/cli-dist` por npm (corepack no llega a repo.yarnpkg.com). Clientes OpenAPI generados con gradle (no commiteados).

## Riesgos residuales
El intermitente puede reaparecer en CI.

## Decisiones y ambigüedades
Se decide no aplicar el arreglo especulativo (barrera de dos `requestAnimationFrame`) por la regla 80.5; confirmar con Pablo.
