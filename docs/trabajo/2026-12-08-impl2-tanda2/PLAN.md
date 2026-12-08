# Plan — Implementación tanda 2 (segunda pasada)

- Fecha: 2026-12-08 · Repos afectados: PasanakuBackend · Predecesor: [cierre-tanda2](../2026-12-08-cierre-tanda2/PLAN.md)
- Resultado observable: microtareas abiertas de tanda2 con código real y su DoD ejecutado.
- Kill-test: la prueba de la microtarea falla sobre `origin/dev` sin el cambio.

## Alcance
- IN: lo listado en la tabla; los planes de origen se actualizan por fila.
- OUT: apps móvil, canales de cobro (cascada sobre semillas de volumen y clientes; no tocado).
- Ambigüedades registradas: ver REPORTE.

## H1 — Implementar lo abierto
**CA:** cada microtarea de la tabla tiene su prueba y su salida en `evidencia/`.
**DoD:** `python3 .claude/hooks/plan_status.py --root .`
**Estado:** HECHO

### H1.S1 — Microtareas
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | (L4L6 H1.S3.M4) Segregación del reporte UIF sin hueco por NULL | generador NULL → rechazo | `./gradlew :servicios:cumplimiento:test --tests *SegregacionDelReporteTest` → 4/0 | HECHO |
| H1.S1.M2 | (L4L6 H1.S3.M6) Titularidad solo contra documento aprobado y vigente | estados no aprobados → no coincide | `./gradlew :servicios:kyc:integrationTest --tests *CUVerificarTitularidadTest` (CI con Docker, success en 57dda524d) | HECHO |
