# Plan — Alarmas del almacén de archivos y del control del ERP contra el libro

- Fecha: 2026-12-25 · Rama: `claude/e6-observabilidad-proveedores-20261225-h20` · Predecesor: #1094
- Resultado observable: los responsables reciben un aviso si el almacén falla seguido, si el ERP tiene documentos sin asiento o si su control diario no terminó.
- Kill-test: hoy esas medidas suben y nadie se entera.

## Alcance
- IN: ALR-30, ALR-31, ALR-32, sus procedimientos y sus ensayos con las consultas reales.
- OUT: las medidas, que son de E10 (almacén) y E14 (ERP).

## H1 — Las tres alarmas suenan y callan cuando corresponde
**CA:** Dada la medida de E10 o E14, cuando pasa el umbral, entonces suena; cuando se arregla, calla; si nunca hubo casos, calla. **DoD:** abajo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | ALR-30, almacén | Más de 5 fallas en 5 minutos | `ensayo_metricas.py` | HECHO |
| H1.S1.M2 | ALR-31 (sin asiento) y ALR-32 (control detenido) | Mira lo que subió en el día, no el total | `ensayo_metricas.py` | HECHO |
| H1.S1.M3 | Procedimientos y contratos | Cada regla con su procedimiento | `comun-pruebas` | HECHO |
