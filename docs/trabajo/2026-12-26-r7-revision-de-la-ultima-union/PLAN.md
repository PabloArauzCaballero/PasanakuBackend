# Plan — Segunda revisión de dinero de la última unión para TEST (R7)

- Fecha: 2026-12-26 · Repos afectados: ninguno (solo lectura y pruebas) · Predecesor: ninguno
- Resultado observable: F1 tiene un veredicto de dinero que nombra el commit exacto que se fusiona.
- Kill-test: una prueba con dinero en rojo en ese commit, o un archivo de dinero distinto del que se probó.

## Alcance
- IN: aportes, garantía, núcleo financiero, inversiones, erp y notificaciones, con su esquema.
- OUT: arreglar código ajeno, fusionar, lanzar CI, tocar servidores, y todo lo de PRODUCCIÓN.

## H1 — Veredicto sobre el commit final
**CA:** Dado el commit final, cuando se compara con el que se probó, entonces lo de dinero es idéntico y no hay fallas.
**DoD:** las microtareas de abajo. **Estado:** HECHO

### H1.S1 — Revisión y pruebas
**CA:** cada servicio de dinero corre entero con PostgreSQL real, y los ataques no crean ni pierden plata.
**DoD:** `evidencia/suites.txt`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Leer lo que cambió de dinero | Sin hallazgos que frenen | `git diff` leído | HECHO |
| H1.S1.M2 | Suites con base real | 0 fallas | `gradlew :servicios:<s>:{test,webTest,contractTest,integrationTest} --rerun` | HECHO |
| H1.S1.M3 | Ataques de concurrencia, reintentos y caídas | La plata cierra al centavo | pruebas propias, no versionadas | HECHO |
| H1.S1.M4 | Comparar el commit final con el probado | Sin diferencias de dinero | `git diff --stat 50c9180b7 61372503e -- <dinero>` | HECHO |
