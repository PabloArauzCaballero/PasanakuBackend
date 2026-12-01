> **AVANCE: 9 / 9 — 100,0 %.**

# Reporte — REVUX-2: revisión UX/UI del portal admin (ciclo central)

- Fecha: 2026-12-01 · Plan: [PLAN.md](./PLAN.md) · Informe: [INFORME-UX.md](./INFORME-UX.md) · Rama: `claude/mvp-revux2-portal` (base `dev` @ `da44e755`)
- Peldaño de evidencia alcanzado: **VERIFIED** para la revisión (capturas tomadas e inspeccionadas, axe ejecutado, consola y red revisadas) contra el **mock del contrato** — no contra el stack real.
- Resultado: **34 hallazgos — Bloqueante 2 · Alta 8 · Media 15 · Baja 9.** Sin cambios de código de producto.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Dependencias instaladas, clientes OpenAPI generados, mock + `ng serve` arriba | `curl :4300/tablero` | PASS (200) |
| H1.S1.M2 | E2E de accesibilidad existente corrido | `yarn playwright test e2e/accesibilidad.e2e.ts` | PASS 1/1 → `evidencia/a11y-e2e.txt` |
| H1.S1.M3 | Capturas 10 pantallas + 5 detalles + ingreso + menú, 390/768/1440 × claro/oscuro | `node capturar.js evidencia normal` | PASS → 96 PNG |
| H1.S1.M4 | Estados vacío y error 503 (doble de red) en 10 pantallas, 1440 claro y 390 oscuro | `node capturar.js evidencia vacio\|error` | PASS → 40 PNG |
| H1.S1.M5 | axe WCAG A/AA por pantalla con sesión, ambos temas; desborde y objetivos táctiles a 390/768; flujos de decisión | `node interacciones.js evidencia` | PASS → `evidencia/axe-y-chequeos.json` (0 violaciones) |
| H1.S2.M1 | INFORME-UX.md con 34 hallazgos (ID, severidad, pantalla, captura, regla, corrección) | `grep -c '^### UX-P-' INFORME-UX.md` | PASS (34) |
| H1.S2.M2 | Este reporte | `head -1 REPORTE.md` | PASS |
| H1.S2.M3 | Commit + push | `git push -u origin claude/mvp-revux2-portal` | PASS (`* [new branch] claude/mvp-revux2-portal`, commit d45cdc05) |
| H1.S2.M4 | Resumen ≤25 líneas a la orquestadora | `send_message session_01979NUjuGtxGjtpR6w8PLXu` | PASS (`{"status":"delivered"}`) |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
$ yarn playwright test e2e/accesibilidad.e2e.ts
Running 1 test using 1 worker
  ✓  1 [chromium] › e2e/accesibilidad.e2e.ts:15:7 › accesibilidad automática (axe-core) › tablero — sin violaciones "serias" ni "críticas" (689ms)
  1 passed (33.6s)

$ grep -c '^### UX-P-' INFORME-UX.md   → 34
$ ls evidencia/*.png | wc -l           → 145
$ ls evidencia/*-vacio-* evidencia/*-error-* | wc -l → 40 (+2 json de log)
axe (axe-y-chequeos.json): 0 violaciones en 29 combinaciones ruta×tema (+ detalle de retiro).
log-normal.json: 0 errores de consola, 0 respuestas 4xx/5xx de /api en el barrido con datos.
```
Scripts de captura (fuera del repo, en el scratchpad de la sesión): `capturar.js`, `interacciones.js`. Sesión = doble `e2e/apoyo/sesion-e2e.ts` reproducido (pantalla de ingreso real, token con forma JWT sin firma).

## No cubierto
- Todo contra el **mock de Prism** (un ejemplo fijo por endpoint): sin listas largas, sin paginación real, sin 409/422 reales.
- **Stack local** no levantado: ni persistencia ni respuestas reales; los hallazgos marcados "datos del mock" (UX-P-05, 07, 11, 28) hay que re-mirarlos con datos reales.
- No se registró ninguna decisión contra servidor (solo validación de cliente en postulación).
- Lector de pantalla y recorrido completo por teclado: no ejecutados (solo axe + foco puntual tras validación).
- Estados **sin conexión** y **sin permiso** por pantalla: no capturados.
- El E2E de accesibilidad del repo cubre **solo `/tablero`**; las pantallas con sesión las cubrí con mi barrido axe, que no queda versionado como test.

## Desvíos del plan
- `yarn` 4 no se podía bajar por corepack (repo.yarnpkg.com no resuelve): se usó `@yarnpkg/cli-dist@4.18.0` desde npm en el scratchpad.
- El build fallaba por faltar `clientes/angular/*`: se generaron con `./gradlew generateOpenApiClients --no-parallel` (como CI). La generación tocó `clientes/dart/*` versionados: se revirtió con `git checkout -- clientes/dart`.
- Al levantar el mock apareció `packages/simulado/ejemplos/aportes/emitirAvisoDePagoSimulado.json` sin versionar: **no es mío, no se commitea**, queda en el árbol de trabajo.
- Las capturas de vacío/error se tomaron en 2 combinaciones (1440 claro, 390 oscuro) en vez de las 6, para acotar tiempo; las de datos sí en las 6.

## Riesgos residuales
- UX-P-01 y UX-P-06 tocan movimiento de dinero: si EJEC-4 replica el patrón de Retiros (resumen por estado de navegación, sin confirmación ni step-up) la entrega queda igual de expuesta.
- UX-P-02 es un defecto de **contrato** (`nucleo-financiero.yaml:1344`), no de UI: requiere cambio de servicio y coordinación.

## Decisiones y ambigüedades
- Severidad Bloqueante reservada a lo que viola una prohibición dura de la regla 91 (importe sin moneda) o permite mover dinero sin ver qué se mueve. Confirmar con la orquestadora.
- Campos contradictorios del mock (UX-P-11) se reportan como defecto de plantilla (no condiciona al estado), no de datos. Confirmar con EJEC-4/dueño de pantalla.
