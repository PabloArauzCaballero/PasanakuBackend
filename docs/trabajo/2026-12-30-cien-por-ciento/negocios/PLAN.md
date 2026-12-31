# Plan — Lote `negocios` de los lotes finales

- Fecha: 2026-12-30 · Rama: `claude/cien-negocios-20261230` (desde `origin/dev` `737e740c3f`) · Guía: `claude/cien-guia-20261230`
- Resultado observable: de un negocio frenado no sale plata, una sola devolución puede salir con dos personas, y quien firma sin documento declara que no tiene relación.
- Kill-test: un retiro o un reverso de un negocio frenado que se acepta sin permiso.

## Alcance
- IN: las filas pendientes de los seis planes del lote.
- OUT: ERP, `garantia`, `aportes`, `tarifas`; encender interruptores; TEST y producción.
- Ambigüedades: ver el reporte, «Preguntas».

## H1 — Las filas del lote, cerradas con prueba
**CA:** cada fila queda HECHA con su prueba, o dice qué falta. **DoD:** suites, recorrido y `scripts/verificar_*.py`. **Estado:** A MEDIAS: falta M5

### H1.S1 — Filas por plan
**CA:** el de H1. **DoD:** el de H1. **Estado:** A MEDIAS: falta M5

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `e1-negocio-frenado`: 7 filas | Probadas | suites de `nucleo-financiero` y `auditoria`, `testBarrido` | HECHO |
| H1.S1.M2 | `e1-retiros-de-negocio-despachados`: M5 a M10 | Probadas | las mismas | HECHO |
| H1.S1.M3 | `freno-de-un-negocio`: recorrido con la salida de plata | Freno real, retiro rechazado | `recorrido_freno_con_salida.py`: 27 PASS | HECHO |
| H1.S1.M4 | `cierre-vinculos` y `e7-vinculos`: declaración, retiros tras confirmar y una sola devolución | Probadas y apagadas | suites, specs, capturas y recorrido | HECHO |
| H1.S1.M5 | Causa común del cribado (`e18` M15 y `cierre-vinculos` H2.S1.M3) | Las tres causas no se distinguen | prueba sobre las tres | A MEDIAS |
