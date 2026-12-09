# Plan — dec3-tanda2-2: cerrar las 8 filas que dejó abiertas tanda2

- Fecha: 2026-12-09 · Repos afectados: PasanakuBackend · Predecesor: 2026-12-09-dec3-tanda2
- Resultado observable: cada una de las 8 filas queda HECHO (DoD corrido, salida en evidencia/), DESCARTADO con su D, o BLOQUEADO con la simulación de tres niveles (regla 65).
- Kill-test: `python3 .claude/hooks/plan_status.py --path` de los cuatro planes sigue listando esas filas como A MEDIAS.

## Alcance
- IN: filas H1.S1.M5, H1.S1.M13 (l1); H1.S1.M2, H1.S2.M4, H1.S2.M7 (l2); H1.S2.M6, H1.S2.M10 (l3l5); H2.S1.M4 (l4l6).
- OUT: filas que exigen a Pablo en persona; DROP real en TEST.
- Ambigüedades: ver REPORTE.

## H1 — Cerrar las filas
**CA:** Dado el estado de dev, cuando se corre el DoD de cada fila, entonces queda HECHO/DESCARTADO/BLOQUEADO con evidencia.
**DoD:** plan_status de los cuatro planes sin las filas en A MEDIAS salvo DECISION_REQUIRED declaradas.
**Estado:** A MEDIAS

### H1.S1 — Las ocho filas
**CA:** cada fila con su estado final y evidencia.
**DoD:** `plan_status.py` de los cuatro planes.
**Estado:** A MEDIAS

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | l4l6 H2.S1.M4 app sin subasta | sin pantalla ni ruta de subasta | `flutter analyze`, `flutter test` | HECHO |
| H1.S1.M2 | l2 H1.S1.M2 tablas de subastas fuera (D27, #805) | tablas no existen en base nueva; contract aborta con filas | aplicar.sql + generadores sin diff | HECHO |
| H1.S1.M3 | l2 H1.S2.M4 cobertura manual 410 (D27) | 410 sin escritura | webTest garantía | HECHO |
| H1.S1.M4 | l2 H1.S2.M7 cifras de disolución/reemplazo de sus dueños | contrato simulado en 3 niveles | tests | BLOQUEADO |
| H1.S1.M5 | l1 H1.S1.M5 BOLA aportes / recaudo | matriz negativa | webTest aportes | HECHO |
| H1.S1.M6 | l1 H1.S1.M13 webhook_pasarela particionada | partición por retención | aplicar.sql + deriva | HECHO |
| H1.S1.M7 | l3l5 H1.S2.M6 sello de cadena | hechos desde el mayor, 3 niveles | test transparencia | BLOQUEADO |
| H1.S1.M8 | l3l5 H1.S2.M10 publicidad | tope; resto DECISION_REQUIRED | CU113Test | HECHO |
