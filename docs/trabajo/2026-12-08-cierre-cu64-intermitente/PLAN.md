# Plan — Cierre del intermitente CU-64 `mismoAcuerdoEnParalelo`

- Fecha: 2026-12-08 · Repos afectados: PasanakuBackend (servicios/grupos, solo verificación) · Predecesor: [2026-12-07-intermitentes-cu64-cu11](../2026-12-07-intermitentes-cu64-cu11/PLAN.md) (H1.S1 HECHO, arreglo ya en dev) y [2026-12-01-mvp-ciclo-central](../2026-12-01-mvp-ciclo-central/PLAN.md) fila H3.S3.M6
- Resultado observable: `CU64TitularYAcuerdoTest.mismoAcuerdoEnParalelo` responde siempre el mismo traspaso o AP-CU64-05, nunca AP-CU64-06, en N corridas seguidas sobre origin/dev.
- Kill-test: una sola corrida roja en el bucle = no hecho.

## Alcance
- IN: verificar que el arreglo de 2026-12-07 (CU64TraspasarCupo + TraspasoRepositorio.yaTraspasadoPor) ya está en dev y cierra H3.S3.M6; bucle de repetición temporal NO commiteado; actualizar filas de ambos planes y REPORTE.
- OUT: todo otro código; no se tocan tests (regla 00 §4), sin timeouts ni reintentos.
- Ambigüedades registradas: el encargo supone que el fix falta; el descubrimiento muestra que ya está en dev (PLAN 12-07 H1.S1). Supuesto: se cierra H3.S3.M6 con evidencia nueva, sin código nuevo de producto. Confirmar con grupos (CU-64).

## H1 — Cerrar H3.S3.M6
**CA:** Dado origin/dev, cuando se repite el test N veces seguidas, entonces 0 fallos y nunca AP-CU64-06.
**DoD:** salida literal en evidencia/; `:servicios:grupos:test` y gates aplicables; filas de ambos planes actualizadas.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Confirmar por código que el arreglo está en dev y la causa (titular antes que idempotencia) | rutas:línea citadas | evidencia/descubrimiento.txt | HECHO |
| H1.S1.M2 | Rojo de control: con el orden viejo (temporal, no commiteado) el reintento da AP-CU64-06 | 06 observado | evidencia/rojo-control.txt | HECHO |
| H1.S1.M3 | Bucle de N corridas sobre dev limpio | 0 fallos en N | evidencia/bucle-verde.txt (100/100) | HECHO |
| H1.S1.M4 | `:servicios:grupos:test` + integrationTest + gates | rc=0 | evidencia/grupos-*.txt | HECHO |
| H1.S1.M5 | Actualizar filas de planes y REPORTE; abrir PR | filas coherentes | git diff | HECHO |
