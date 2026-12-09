# Plan — Decisiones 3: cierre de filas abiertas de tanda2 (l1, l2, l3l5, l4l6)

- Fecha: 2026-12-09 · Repos afectados: PasanakuBackend (tarifas, entregas, publicidad, docs) · Predecesor: 2026-12-08-impl4-tanda2, 2026-12-09-dec2-*
- Resultado observable: filas de los planes tanda2 cerradas con DoD corrido, o declaradas A MEDIAS/DECISION_REQUIRED con lo que falta
- Kill-test: un `grupo_iniciado` repetido que duplique filas congeladas, o un cuerpo con `saldoRetenido` que se acepte
- Decisiones citadas: D26, D29 (ya aplicadas por dec2); D12/D27 (subastas: ya en dev). Las filas de este plan no dependen de una decision nueva.

## Alcance
- IN: tanda2-l3l5 H3.S1.M3 y H1.S2.M10 (parcial); tanda2-l2 H1.S2.M6; tanda2-l4l6 H2.S1.M4 (verificacion parcial)
- OUT: filas que exigen a Pablo (D32, jurídico, TEST con backup), el servicio `organizador`, apps de Flutter sin SDK
- Ambigüedades registradas: ver REPORTE.md

## H1 — Filas cerradas o avanzadas
**CA:** Dado el estado de dev, cuando se corre el DoD de cada fila, entonces queda HECHO con salida en `evidencia/`, o A MEDIAS con lo que falta.
**DoD:** gates de CI a mano (testBarrido, verificar_criterios, spotless, generadores sin diff).
**Estado:** A MEDIAS

### H1.S1 — Lote
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | l3l5 H3.S1.M3 · congelar parametros al iniciar el grupo | mismo grupo_iniciado dos veces congela una vez; version nueva no cambia al grupo | `integrationTest --tests *CU132*` 15/0 | HECHO |
| H1.S1.M2 | l2 H1.S2.M6 · `saldoRetenido` fuera del contrato de entregas | cuerpo con el campo → 400 | `entregas:webTest` 11/0 | HECHO |
| H1.S1.M3 | l3l5 H1.S2.M10 · tope de publicidad bajo carrera | dos clics concurrentes, uno cobrado | `publicidad:integrationTest --tests *CU113Test*` 10/0 | HECHO |
| H1.S1.M4 | l4l6 H2.S1.M4 · app sin subasta, mock 410 | DoD con Flutter | `dart analyze` + `flutter test` · 2026-12-09 (dec3-cierres-2, D12/D27): HECHO. `flutter analyze` → No issues found (exit 0); `flutter test --exclude-tags golden` → 2118 passed, 1 skipped, exit 0; simulado `vitest run` → 554 passed (6 archivos); `grep -i subasta apps/movil/lib apps/movil/test` solo 2 comentarios históricos. El contrato de entregas 4.0.0 ya no declara las diez operaciones: el simulado responde 404 (no 410), supersede el «410» del CA por decisión de contrato (`packages/simulado/generado/entregas.json`: «Las rutas dejan de existir (404, ya no 410)»). Evidencia: `docs/trabajo/2026-12-09-dec3-cierres-2/evidencia/H1S1M2-*.txt`. No cubierto: goldens (otra etiqueta, Linux) y recorrido en dispositivo. | HECHO |
