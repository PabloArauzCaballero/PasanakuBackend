# Plan — 303, semillas de tarifas sin repetidos

- Fecha: 2026-12-26 · Repos afectados: PasanakuBackend · Predecesor: 281
- Resultado observable: sembrar los catálogos cualquier día deja una sola fila vigente por impuesto y por umbral.
- Kill-test: sembrar, correr las vigencias diez días atrás y volver a sembrar; si aparece una fila más, no está hecho.

## Alcance
- IN: semillas 05 y 06, corrección de bases ya sembradas, regla R-TAR-32 y su prueba.
- OUT: cálculos, asientos y devengos ya hechos: no se tocan.
- Ambigüedades registradas: si dos filas vigentes dicen cosas distintas, no se elige; se detiene y lo decide una persona.

## H1 — Un impuesto rige una sola vez
**CA:** Dado un catálogo sembrado, cuando se siembra otro día, entonces no aparece otra fila vigente.
**DoD:** los cuatro escenarios de `evidencia/` y la suite de tarifas en verde.
**Estado:** A MEDIAS

### H1.S1 — Catálogo, corrección y regla
**CA:** la base impide dos vigentes. **DoD:** `evidencia/siembra-en-dos-dias.txt`. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Las semillas no agregan si ya hay uno vigente | Segunda siembra en otro día: mismas filas | escenario A | HECHO |
| H1.S1.M2 | Corrección de bases con repetidos, sin borrar | Queda uno vigente; la segunda aplicación no cambia nada | escenario B | HECHO |
| H1.S1.M3 | Con valores distintos se detiene | Nombra el código y no cambia nada | escenario C | HECHO |
| H1.S1.M4 | R-TAR-32 en la base | Rechaza un segundo vigente | escenario D | HECHO |
| H1.S1.M5 | Prueba automática | Corre en la suite de tarifas | `integrationTest --tests '*SemillasSinRepetidos*'` | TODO |
| H1.S1.M6 | Suites de tarifas y cumplimiento | 0 fallas | `:servicios:tarifas:integrationTest`, `:servicios:cumplimiento:integrationTest` | TODO |
