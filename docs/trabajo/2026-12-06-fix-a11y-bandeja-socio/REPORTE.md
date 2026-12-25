# Reporte — test:a11y de la bandeja del socio vence por plazo en CI

> **AVANCE: 7 / 7 — 100,0 %.**

- Fecha: 2026-12-06 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/fix-a11y-bandeja-socio-plazo` (desde `origin/dev` 69997bd35)
- Peldaño de evidencia: `TESTED` (suite dirigida + `yarn test:front --force` de la raíz en frío: 16/16, exit 0, 0 cached; `evidencia/10`). Sin prueba visual: el cambio de esta tanda es solo `turbo.json`.

## Causa raíz (medida)

El tiempo de esas pruebas lo gasta **axe**, no el montaje. Spec temporal instrumentado (`evidencia/01-medicion.txt`):

| Caso | Nodos DOM | montar (sin carga) | axe (sin carga) | axe (con 30 procesos compitiendo por CPU) |
|---|---|---|---|---|
| datos (`correcto`) | 193 | 11–54 ms | 178–282 ms (1.ª vuelta +100 ms de calentamiento) | 1 065–1 739 ms |
| 30 carpetas (`tope`) | 761 | 15–25 ms | 788–829 ms | **5 131–5 528 ms** |

- En CI (job 146149662732) el paso f3 corre los 16 workspaces en paralelo con turbo: `dark · bandeja 30 carpetas` tardó 4 823 ms (con calentamiento ya hecho) y `light · 30 carpetas` 5 344 ms. Es trabajo real de axe sobre 761 nodos en jsdom, que con la CPU compartida pasa los 5 s. Reproducido en local con la CPU cargada: `light · bandeja 30 carpetas` falló por el plazo de 5 000 ms (`Tests 1 failed | 19 passed (20)`).
- `light · bandeja datos` (5 254 ms en CI y 894 ms en `dark`) es la primera prueba del archivo: suma el calentamiento de axe/jsdom y la contención más alta, porque al principio del paso los otros workspaces todavía están compilando. Todas las pruebas `light` de CI tardan entre 1,5× y 5× lo que su gemela `dark`.
- Calentar axe en un `beforeAll` no alcanza: el caso de 30 carpetas ya está caliente y con carga pasa igual los 5 s.

## Corrección

Un solo archivo: `packages/chat-socios/src/bandeja-del-socio/bandeja-del-socio.a11y.spec.ts`. La constante `PLAZO_CON_AXE_MS = 20_000` lleva la medición escrita en el comentario y se aplica a las 14 pruebas que pasan axe (claro/oscuro × 5 bandejas + conversación + diálogos). Sigue el patrón que ya existe en `packages/ui/src/catalogo/catalogo.a11y.spec.ts:16-29` (30 s para 9,9 s medidos) y en `apps/backoffice/src/app/rutas/tablero/catalogo/catalogo.a11y.spec.ts:38,53` (20 s). 20 s son unas 3,6 veces el peor caso medido (5,5 s). Las 6 pruebas de teclado y foco no pasan axe y siguen con el plazo por omisión. No se quitó ningún caso, ninguna aserción ni ninguna regla de axe: quedan los 20 casos, con el borde de 30 carpetas incluido, y `toHaveNoViolations()`.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Causa medida: axe sobre 761 nodos tarda 5,1–5,5 s con carga; fallo reproducido | spec instrumentado + spec real con 30 procesos `yes` | PASS — `evidencia/01-medicion.txt` |
| H1.S1.M2 | Plazo explícito y justificado en las 14 pruebas con axe, solo en el spec | `git diff --stat` | PASS — 1 archivo, 14+/3− |
| H1.S1.M3 | test:a11y del paquete en verde, también con la CPU cargada (30 carpetas: 5 802 / 5 490 ms, ahora dentro del plazo) | `yarn workspace @aportaya/chat-socios test:a11y` | PASS — `Tests 20 passed (20)` ×2 — `evidencia/02-test-a11y.txt` |
| H1.S1.M4 | test:front del paquete | `yarn workspace @aportaya/chat-socios test:front` | PASS — `Tests 80 passed (80)` — `evidencia/03-test-front.txt` |
| H1.S1.M5 | lint (con `pruebas/verificar.py`) y typecheck | `yarn workspace @aportaya/chat-socios lint` / `typecheck` | PASS — `TODO OK`, exit 0 / exit 0 — `evidencia/04-lint-typecheck.txt` |
| H1.S1.M6 | test:a11y de la raíz (paso f3) | `yarn test:a11y` | PASS — `Tasks: 16 successful, 16 total` — `evidencia/05-suites-raiz.txt` |

## A medias
Ninguno. H1.S1.M7 cerrado: causa = `simulado#test:front` sin dependencia de su propio `build`; fix en `packages/simulado/turbo.json`. Cold run 16/16 (`evidencia/08`, `09`, `10`, `11`).

## Pendiente

ninguna

## Evidencia

- `evidencia/07-raiz-y-movil-salida-cruda.txt`: SALIDA CRUDA (cola + exit code) de `yarn test:front` de la raíz (con caché, y las dos corridas `--force` que fallan) y de los tres scripts de `@aportaya/movil`. `06-test-front-movil-linux.txt` es un resumen filtrado por script, no salida cruda.
- `evidencia/01-medicion.txt`: tiempos del CI, local sin carga, spec instrumentado (montar vs axe) sin carga y con carga, y el spec real fallando con carga antes del cambio.
- `evidencia/02-test-a11y.txt`: test:a11y del paquete después del cambio, sin carga y con carga (tiempo por prueba).
- `evidencia/03-test-front.txt` · `evidencia/04-lint-typecheck.txt` · `evidencia/05-suites-raiz.txt`.

```text
$ yarn ng test --include=src/**/*.a11y.spec.ts --reporters=verbose   (con 30 procesos yes, DESPUÉS del cambio)
light · bandeja 30 carpetas 5802ms
dark · bandeja 30 carpetas 5490ms
 Test Files  1 passed (1)
      Tests  20 passed (20)
```

## No cubierto
- Corrida de la raíz en frío: resuelta (ver `evidencia/10`). Prerrequisitos de entorno fuera del grafo de turbo: `./gradlew generateOpenApiClients --no-parallel` y `yarn workspace @aportaya/movil build`.

- No se corrió en un runner de GitHub: la carga de CI se simuló con 30 procesos `yes` en una Mac de 10 núcleos. El CI del PR es lo que lo confirma.
- Para correr las suites en local hizo falta generar los clientes OpenAPI (`./gradlew generateOpenApiClients`) y los `.g.dart` (paso f0d). Son artefactos de build ignorados por git y no se commitean.

## Desvíos del plan

- Se agregaron H1.S1.M6 y H1.S1.M7 (suites de la raíz). El encargo las pedía y no estaban en la primera versión del plan.

## Riesgos residuales

- Si el runner de CI se vuelve más de 3,6 veces más lento que el peor caso medido, el caso de 30 carpetas puede volver a vencer. La mitigación de fondo sería reducir el trabajo de axe (menos DOM por carpeta en la vista) o bajar la concurrencia de turbo en f3. Las dos quedan fuera del alcance de esta tarea.

## Decisiones y ambigüedades

- Elegí un plazo explícito y justificado, en lugar de calentar axe en un `beforeAll` o de achicar el caso. La medición muestra que el caso de 30 carpetas, ya caliente, pasa los 5 s por trabajo legítimo, y achicarlo debilitaría el borde. Patrón seguido: `packages/ui/src/catalogo/catalogo.a11y.spec.ts`. Confirmar con Pablo si prefiere otro valor de plazo.
