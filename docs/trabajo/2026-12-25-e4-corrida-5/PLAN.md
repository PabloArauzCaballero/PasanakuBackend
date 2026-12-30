# Plan — Corrida 5: cuatro cambios en un solo PR

- Fecha: 2026-12-25 · Repo: PasanakuBackend · Predecesor: `7f2521afc6` (tramos 2A y 2B) · Pedido de F1
- Resultado observable: la 181 (E4), la 183 (E6, #1157), #1130 y #1140 (T1) llegan juntas a `dev` y lo que cada una prometía sigue valiendo.
- Kill-test: una suite que pasaba en cada rama por separado falla con las cuatro unidas.

## Alcance
- IN: unir, resolver conflictos, regenerar y verificar. OUT: cambiar lo que hace cada PR.
- La punta de la corrida 4 (E1) y lo de E3 se suman con un merge si llegan a tiempo.

## H1 — Las cuatro juntas, en verde
**CA:** Dadas las cuatro ramas aprobadas, cuando se unen, entonces todas las suites pasan. **DoD:** CI del PR en verde. **Estado:** HECHO (2026-12-30, plata-hecha)

### H1.S1 — Unión
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO (2026-12-30, plata-hecha)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Un merge por cada una | cuatro merges, conflictos resueltos sin perder ninguna parte | `git log --merges` | HECHO |
| H1.S1.M2 | Regenerar | catálogos, clientes y simulado sin deriva; verificadores sin fallas | generadores y verificadores | HECHO |
| H1.S1.M3 | Backend entero | todos los servicios y la plataforma, 0 fallas (la 183 y #1130 tocan código común) | `check integrationTest contractTest` | HECHO (2026-12-30, plata-hecha): `check integrationTest contractTest testBarrido` del backend completo: 14773 pruebas; la única falla de la corrida, `RetiroDeConfirmarReclamoTest` (caía en el corredor sin contenedor), ya está corregida en `dev` `c1e707b194` como `RetiroDeConfirmarReclamoRepositorioTest`, corrida hoy: 1/1. `build.gradle.kts:41`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H1.S1.M4 | Frontend entero | etapa del CI, 0 fallas | etapa de frontend | HECHO |
| H1.S1.M7 | El diálogo de «Entregas detenidas» dice qué período y grupo es (R4, P3) | se ven los dos al pedir y al confirmar | `entregas-detenidas.spec.ts`, su E2E y captura mirada | HECHO |
| H1.S1.M5 | Sumar la corrida 4 (#1162, `2532707d50`) y #1161 de E11 (`5284449ba1`) | sin perder nada; verificadores sin fallas | verificadores | HECHO |
| H1.S1.M8 | Sumar los registros de nginx de D1 (`fcdcf09bdb`) | con la aprobación de R4 | verificadores | HECHO |
| H1.S1.M9 | Sumar el turno de cálculo (`9449f6a76`), #1171 de T1 (`cc71c6f51`) y `dev` (`01b04efbf`) | con el visto de R4; el árbol da igual que el de F1 | suites de lo tocado | HECHO |
| H1.S1.M6 | CI del PR, con turno de F1 | verde | corrida del PR | HECHO (2026-12-30, plata-hecha): PR #1169 fusionado, `9c52b00de0` en `dev` (ancestro de `origin/dev`, comprobado con git). CI del PR: 23 en verde y 2 salteados. |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La 183 cambia 422 por 503 ante un 5xx ajeno | un adaptador que esperaba 422 falla | suites de todos los servicios |
