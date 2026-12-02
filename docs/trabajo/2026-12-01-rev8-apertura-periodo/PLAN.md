# Plan — REV8 · revisión estricta de EJEC8 (apertura de periodos, B-15)

- Fecha: 2026-12-02 · Repos: PasanakuBackend (solo docs) · Predecesor: EJEC8 `claude/mvp-ejec8-apertura-periodo` @ `54cfb980`
- Resultado observable: Pablo y la orquestadora leen en `INFORME.md` un veredicto PASS/FAIL/BLOCKED por cada uno de los 9 ítems pedidos, con salida literal, y hallazgos R8-NN con severidad, archivo:línea, reproducción y corrección.
- Kill-test: un ítem con veredicto sin salida literal pegada, o un hallazgo sin archivo:línea.

## Alcance
- IN: lectura del diff `origin/dev...54cfb980`, ejecución de tests de `servicios/grupos` contra Postgres real, consultas SQL de reproducción, docs de dominio.
- OUT: corregir código de producto (prohibido por el encargo). Stack completo con Docker si no hay daemon (se declara BLOCKED).
- Ambigüedades: ver INFORME §ambigüedades (a Pablo).

## H1 — Informe de revisión
**CA:** Dado el pedido de 9 verificaciones, cuando se lee INFORME.md, entonces cada una tiene veredicto y evidencia.
**DoD:** `grep -c '^### V' INFORME.md` → 9; rama publicada (`git ls-remote`).
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Descubrimiento: causa raíz vs síntomas (V1) | hechos con ruta | `git grep` pegado en evidencia | HECHO |
| H1.S1.M2 | Rojo→verde con rol real (V2) | 8/8 verde con cambio, rojo sin él | salida gradle en `evidencia/` | HECHO |
| H1.S1.M3 | Concurrencia trabajo×2 + inicio (V3) | reproducción SQL/test | salida en `evidencia/` | HECHO |
| H1.S1.M4 | Zona horaria y bordes (V4) | análisis + prueba | salida en `evidencia/` | HECHO |
| H1.S1.M5 | Regla de negocio N-1 impago (V5) | cita docs | `grep` pegado | HECHO |
| H1.S1.M6 | Visibilidad del trabajo (V6) | comparación con patrón | `grep` pegado | HECHO |
| H1.S1.M7 | Efecto en cuota 1 / eventos (V7) | cita código | `grep` pegado | HECHO |
| H1.S1.M8 | Recorrido real o tramo periodo 2 (V8) | ejecutado o BLOCKED | salida | HECHO |
| H1.S1.M9 | Palabras del reporte vs evidencia (V9) | lista | INFORME | HECHO |
| H1.S1.M10 | INFORME + REPORTE + push | rama publicada | `git ls-remote` | HECHO |
