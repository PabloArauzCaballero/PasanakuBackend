# Plan — El CI del frontend en partes, sin perder una prueba (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: #1069 y #1077
- Resultado observable: el control obligatorio «Frontend» deja de tardar 58 minutos.
- Kill-test: sacar una prueba de una parte. Si el control sigue verde, no sirve.

## Alcance
- IN: `ci.yml` (frontend, goldens, iOS y espera de «Los cinco corredores») y cuatro guiones en `scripts/ci/`.
- OUT: las pruebas, sus reintentos y sus tiempos; `playwright.config.ts`; los guiones de la app.
- Ambigüedades registradas: ninguna. Tres partes: lo acordó F1.

## H1 — Las mismas pruebas, en menos tiempo
**CA:** Dado un PR del frontend, cuando corre el CI, entonces corre cada prueba de antes y «Frontend» da verde solo si pasaron
todas. **DoD:** las tres partes corridas suman la lista de Playwright. **Estado:** HECHO

### H1.S1 — Partir, no repetir y sumar
**CA:** ninguna prueba menos. **DoD:** las cinco microtareas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | E2E del backoffice en tres partes | Las tres terminan en verde | `correr_e2e_backoffice.sh 1`, `2` y `3` | HECHO |
| H1.S1.M2 | La suma se controla prueba por prueba | Falta, sobra, repetida o vacía dan rojo | `sumar_e2e.py --self-test` → 8/8, y sobre las tres partes → OK | HECHO |
| H1.S1.M3 | Las pruebas de la app corren una vez | Solo la app queda fuera de f2 y f3 | `paquetes_de_f2.sh` → 0 | HECHO |
| H1.S1.M4 | Los clientes Dart se generan una vez | Un generado que falta da rojo | `clientes_dart_completos.py --self-test` → 0 | HECHO |
| H1.S1.M5 | El flujo es válido | Sin errores nuevos | `actionlint` sobre `ci.yml` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un control salteado cuenta como verde en GitHub | Fusionar sin pruebas | «Frontend» corre siempre y exige `success` en cada pieza |
| La caché devuelve algo viejo | App compilada con otro contrato | La clave es el contenido de los clientes, el guion y Flutter |
