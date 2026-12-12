# H1.S1.M5 — Pantalla de parámetros/tarifario del backoffice (CU-132, `TARIFARIO_ADMINISTRAR`)

Hallazgo: la pantalla YA existía (`apps/backoffice/src/app/rutas/configuracion/parametros/`, nov-2026) con su E2E visual; la fila decía «no abordada» y no tenía prueba visual en este árbol. Se verificó de verdad y se corrigió un defecto.

Peldaño: **VERIFIED con backend simulado** (regla 80.3.10): el E2E intercepta la red (`page.route`); la escritura real y el rechazo de dos personas se prueban en `tarifas` (CU-132 / `ParametrosWeb`, `CuatroOjos`). No se afirma integración.

## Defecto encontrado MIRANDO las capturas (regla 95.7.2)
En tablet (834 px) la tabla del historial partía el valor («6.0000/00») y «Único» («Únic/o»): ilegible (95.4.4). Causa: `td { overflow-wrap: anywhere }` deja a la tabla encoger las columnas a un carácter. Arreglo: `.tabla-historial .num, .nivel { white-space: nowrap; overflow-wrap: normal }` y clase `nivel` en la celda. Prueba que lo detecta: aserción «valor y nivel sin partir» en el E2E; **falla sin el arreglo** (tablet light: `Error: tablet light: valor y nivel sin partir`) y pasa con él.

## Salidas
```
yarn ng test (configuracion/**/*.spec.ts, sin a11y)   Test Files 10 passed · Tests 52 passed
yarn ng test (configuracion/**/*.a11y.spec.ts)        Test Files 1 passed · Tests 4 passed
yarn typecheck                                        exit 0
yarn lint (ng lint + verificar_frontend.py backoffice) TODO OK (exit 0)
npx playwright test e2e/visual-parametros-financieros.e2e.ts --trace off --retries=0 (1 worker, chromium)   17 passed
```
Cobertura de la fila (cuatro estados): cargando (nuevo test, esqueleto `role=status` con nombre + `aria-busy`), con datos (3 viewports × 2 temas), vacío (orienta: dice por qué y qué hacer), error (accionable, «Volver a intentar», sin el detalle crudo del backend). Además: errores por campo con `aria-invalid`, quién propuso/aprobó con nombre, identidad caída.
Consola: cada test de datos exige consola sin errores y sin desborde horizontal.
Capturas inspeccionadas (una por una): `M5-capturas/` — móvil/tablet/escritorio × claro/oscuro, vacío (móvil claro), error (escritorio oscuro), cargando (tablet oscuro). En móvil la tabla se vuelve tarjetas sin perder información ni acciones.

## No cubierto
- Contra el backend real y el stack completo (E2E real): no corrió.
- Teclado/lector de pantalla manual: solo axe de `configuracion.a11y.spec.ts` (4/0).
- El «historial» usa el contrato `VersionDeParametro` vía simulacro; no se comparó contra la respuesta real de `tarifas`.
- La pantalla de «tarifario» (versiones de tarifa, `pantalla-de-tarifario.ts`, CU-34) no se tocó ni se capturó: la fila pedía la de CU-132.
