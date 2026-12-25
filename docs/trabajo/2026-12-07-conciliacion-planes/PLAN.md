# Plan — Conciliación de planes viejos con lo ya mergeado (2026-12-07)

- Fecha: 2026-12-07 · Repos afectados: PasanakuBackend · Predecesor: planes 2026-12-01 / 2026-12-05
- Resultado observable: cada fila listada del encargo queda en su estado REAL, con evidencia literal en `evidencia/` de ESTA carpeta (o con las cuatro respuestas de la regla 40 actualizadas si sigue abierta).
- Kill-test: una fila marcada HECHO cuyo comando del DoD no figure con salida en `evidencia/`.

## Alcance
- IN: filas del encargo en los PLAN/REPORTE de marketplace-socios (OLA-2 L2/L4/PLAN, OLA-3 L2/L3), mvp-ciclo-central H2.S1.*, ejec5 H1.S1.M4, ejec10 (H4.S1.M2, H15.S4.M2, H17.S3.M2 + su TODO), ejec6 H6.S2.M3 (+ `SnapshotRepositorio` de transparencia).
- OUT: filas DECISION_REQUIRED, mvp H3.S3.M6 y H3.S3.M9, cualquier otro código.
- Ambigüedades: ninguna nueva.

## H1 — Conciliar filas con evidencia real
**CA:** Dado el plan viejo, cuando se corre/lee la evidencia real, entonces la fila dice HECHO solo con salida pegada; si no, A MEDIAS con las cuatro respuestas.
**DoD:** tabla fila→antes→después→evidencia en REPORTE.md; `plan_status.py` de cada plan sin errores.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | OLA-2/L4 (H1.S0.M4, H1.S6.M4, H2.S2.M3) + OLA-2/PLAN (H2.S4.M5, H2.S6.M6) | estado real | `gh api` checks + texto | HECHO |
| H1.S1.M2 | OLA-2/L2 H1.S3.M2 re-ejecutar verificar_criterios; H2.S1.M3/M11/M12 | estado real | `python3 scripts/verificar_criterios.py` | HECHO |
| H1.S1.M3 | OLA-3/L2 H3.S2.M8 y OLA-3/L3 H3.S3.M7 | estado real | lectura de evidencia + código | HECHO |
| H1.S1.M4 | mvp-ciclo-central H2.S1.* | estado real | `plan_status.py` ejec3/4/7b | HECHO |
| H1.S1.M5 | ejec5 H1.S1.M4 | estado real | comando del DoD | HECHO |
| H1.S1.M6 | ejec10 H4.S1.M2, H15.S4.M2, H17.S3.M2 y TODO | estado real | dart analyze / ci_pasos.sh / gradle | HECHO |
| H1.S2.M1 | ejec6 H6.S2.M3: leer bajo `lectura_por_titular`, quitar `comoSistema` | test contra PG real + matriz negativa | gradle `:servicios:transparencia:integrationTest` | HECHO |
| H1.S3.M1 | REPORTE.md propio, commit/push, PR a dev, gemelo a test | PR abierto | `gh api` | HECHO |
