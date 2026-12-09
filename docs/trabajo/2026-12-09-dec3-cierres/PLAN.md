# Plan — Cierres dec3: filas abiertas de 10 planes chicos

- Fecha: 2026-12-09 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-09-dec2-*`, `2026-12-08-*`
- Resultado observable: cada fila abierta de los 10 planes queda HECHO con su DoD corrido y salida en la evidencia de su plan, o queda A MEDIAS/BLOQUEADO con la causa demostrada y (regla 65) simulada en tres niveles si falta un colaborador.
- Kill-test: una fila marcada HECHO cuyo comando no pasa hoy sobre `origin/dev`.

## Alcance
- IN: filas y evidencia de los planes listados; código solo si una fila lo exige.
- OUT: `2026-09-28-testflight-ios` y toda fila que exige a Pablo en persona (firma D32, iPhone, ticket de GitHub, asesor jurídico, proveedores); contracción de tablas en TEST; despliegues.
- Ambigüedades: ninguna nueva.

## H1 — Revisión fila por fila
**CA:** Dado cada fila abierta de los 10 planes, cuando se re-ejecuta su DoD sobre `origin/dev`, entonces su estado coincide con lo observado.
**DoD:** `python3 .claude/hooks/plan_status.py --path <PLAN>` por plan, citado en REPORTE.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | impl-backoffice-viejos H1.S1.M3 (GOBIERNO_SESIONAR, #788 ya en dev) | webTest 6/6 | `:servicios:cumplimiento:webTest --tests '*SesionDeComiteWebTest*'` | HECHO |
| H1.S1.M2 | impl3-decisiones-producto H3.S1.M4 (decidir y declarar paso 2) | grep con la lectura viva | grep pegado | HECHO |
| H1.S1.M3 | impl3 H1.S1.M2 (`AgregadosRepositorioTest` con base real) | 7 casos verdes | `:servicios:transparencia:integrationTest --tests '*AgregadosRepositorioTest*'` | EN CURSO |
| H1.S1.M4 | impl-backoffice-viejos H1.S1.M2 (vacíos) | triage con evidencia | auditoría + specs | TODO |
| H1.S1.M5 | cierre-tanda2 M2–M5 (recontar) | números = plan_status | `plan_status.py` | TODO |
| H1.S1.M6 | organizador H2.S1.M2 y H4.S1.M2 | triage honesto | grep | TODO |
| H1.S1.M7 | produccion-beta H2.S1.M3 y H3.S1.M1 | triage | tests | TODO |
| H1.S1.M8 | kong H6.S1.M10 (intermitente) | repeat-each | playwright | TODO |
| H1.S1.M9 | MinIO local: portal-socios H2.S1.M3, correcciones-resto H1.S1.M4, recorridos H2.S2.M2 | importación PASS contra S3 local | playwright / compose | TODO |
| H1.S1.M10 | gates, merge origin/dev, REPORTE, PR | gates verdes | ver tarea | TODO |
