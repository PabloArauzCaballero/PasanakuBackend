# Plan — dec4 cierres: planes chicos abiertos

- Fecha: 2026-12-09 · Repos afectados: este (solo docs/evidencia; código solo si una microtarea lo exige) · Predecesor: dec3-cierres, dec3-cierres-2
- Resultado observable: cada fila abierta de los 7 planes chicos queda HECHO, o con motivo y simulación de tres niveles (regla 65), o dejada a Pablo con la acción exacta.
- Kill-test: `grep` de filas abiertas en los 7 planes sigue igual que al arrancar → no se cerró nada.

## Alcance
- IN: kong-capturas (H1.S3.M5, H6.S1.M10), dec3-cierres (H1.S1.M6-M8), dec3-cierres-2 (H1.S1.M3-M4), deep-link H3.S1.M2, impl3-producto H3.S1.M5, produccion-beta H2.S1.M3, recorridos (H2.S1.M2 sistemas, H2.S4.M1).
- OUT: `2026-09-28-testflight-ios` (iPhone de Pablo); ticket GitHub y reclonado (D20, Pablo); firma D32 (ya hecha); backup/contraer en TEST (acción destructiva compartida); decisión CU-69 y publicidad/CU-93 (Pablo).
- Ambigüedades: ¿frenar CU-69 con tope 0? DECISION_REQUIRED, a Pablo (D31 no lo nombra).

## H1 — Triage y cierre de lo cerrable
**CA:** Dado cada fila abierta, cuando se re-triagea contra `origin/dev`, entonces queda con estado y causa verificados y lo ejercitable en local queda con salida pegada.
**DoD:** PLAN/REPORTE actualizados, gates a mano, un PR a dev.
**Estado:** TODO

### H1.S1 — Filas
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | produccion-beta H2.S1.M3: rechazo vivo con topes 0 y pagos en marcha (stack local) | alta nueva rechazada con servicio vivo; datos existentes intactos; asientos de pagos siguen cuadrando | evidencia/H1S1M1-*.txt | TODO |
| H1.S1.M2 | recorridos H2.S1.M2 sistemas: Prometheus+Collector local, 3 niveles | pantalla = fuente, con operador y sin permiso | evidencia/H1S1M2-*.txt | TODO |
| H1.S1.M3 | impl3 H3.S1.M5: parte de código (`CesionRepositorio`) triage | clasificar uso real | grep + test | TODO |
| H1.S1.M4 | kong H6.S1.M10: buscar trace nuevo de CI | traza nueva o sin cambio | `gh api` runs | TODO |
| H1.S1.M5 | Filas de Pablo: deep-link M2, kong M5, cierres M6-M8, cierres-2 M3-M4: re-triage escrito | estado actual declarado | lectura | TODO |
