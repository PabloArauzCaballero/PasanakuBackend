# Plan — La prueba de accesibilidad del tablero espera a la pantalla (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: ninguno
- Resultado observable: `accesibilidad.e2e.ts` no falla según cuánto tarde Angular en pintar.
- Kill-test: analizar la página apenas aparece el buscador y que no dé violaciones.

## Alcance
- IN: `apps/backoffice/e2e/accesibilidad.e2e.ts`.
- OUT: el producto, los reintentos y los tiempos de Playwright.
- Ambigüedades registradas: ninguna.

## H1 — La prueba mide la pantalla terminada
**CA:** Dado el tablero, cuando axe lo analiza, entonces sus controles ya tienen nombre y estado.
**DoD:** la causa medida y la prueba en verde repetida.
**Estado:** HECHO

### H1.S1 — Causa y corrección
**CA:** La causa explica las dos violaciones vistas.
**DoD:** Playwright sobre el tablero.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir | Analizar al aparecer el buscador da las mismas dos violaciones | sonda con `MutationObserver` → 3 de 3 | HECHO |
| H1.S1.M2 | Esperar por condición | La prueba espera el estado del buscador y el nombre de la campana | `playwright test accesibilidad.e2e` ×5 → verde | HECHO |
