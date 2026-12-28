# Plan — medición UIF de operaciones en bolivianos

- Fecha: 2026-12-28 · Rama: `claude/f1-cierre-erp-20261227` · Predecesor: rama `claude/e18-cotizacion-diaria-20261225`
- Resultado observable: una operación en bolivianos se mide con la cotización que guarda la carga diaria.
- Kill-test: con solo la fila de la carga diaria, una operación en bolivianos queda sin evaluar.

## Alcance
- IN: traer y adaptar los commits `7f2fa14100`, `51064bd16b`, `fa39aa18b6`, `6d312fdf88`, `c83281fa9c`, `19cf8138e3`, `b92081eee3`.
- OUT: reescribirlos; los demás bloques de rescate tienen su propio plan.

## H1 — Las operaciones en bolivianos se miden
**CA:** Dado solo la cotización de la carga diaria, cuando llega una operación en bolivianos, entonces se evalúa y guarda con qué cotización.
**DoD:** suites de `cumplimiento`, `tarifas` y backoffice tocadas y `verificar_*.py` en verde. **Estado:** EN CURSO

### H1.S1 — Traer los commits
**CA:** el de H1. **DoD:** el de H1. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Traer `7f2fa14100` | la fila de la carga diaria mide | pruebas de cumplimiento | EN CURSO |
| H1.S1.M2 | Traer `51064bd16b` | cotización manual por dos personas | pruebas de tarifas | TODO |
| H1.S1.M3 | Traer `fa39aa18b6` y `6d312fdf88` | corregir vuelve a medir | pruebas de cumplimiento y tarifas | TODO |
| H1.S1.M4 | Traer `c83281fa9c`, `19cf8138e3`, `b92081eee3` | pantalla y barridos | pruebas de backoffice y tarifas | TODO |
| H1.S1.M5 | Regresión y verificadores | sin fallas | suites completas | TODO |

Contrato simulado (regla 65): el cambio no depende de un tercero; la cotización llega como fila sintética, correcta, límite e inválida.
