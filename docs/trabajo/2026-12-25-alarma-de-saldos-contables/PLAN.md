# Plan — Alarma del control diario de saldos contables (condición 68)

- Fecha: 2026-12-25 · Rama: `claude/e6-observabilidad-proveedores-20261225-h17` · Predecesores: #1092 y la rama de E15 con el control (`-h13`)
- Resultado observable: si el saldo de una cuenta contable no da lo mismo que sus movimientos, o el control no corre, Tesorería y Sistemas reciben un aviso.
- Kill-test: cargar un control con una cuenta distinta. Sin la alarma, nadie se entera.

## Alcance
- IN: ALR-27 y ALR-28 sobre la función de E15; ALR-29, pedida por E5, para las cuentas de cobro que no se pueden comprobar.
- OUT: el control en sí (E15) y el contador (E5).

## H1 — El control avisa
**CA:** Dado un control con diferencias, atrasado o que nunca corrió, cuando se evalúan las alarmas, entonces suena la que corresponde y calla al normalizarse. **DoD:** abajo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | ALR-27 y ALR-28 | Suenan y callan en los cuatro casos | `evaluar_alarmas.py` contra la base | HECHO |
| H1.S1.M2 | ALR-29 | Suena enseguida por credencial; por otra causa, si persiste | `ensayo_metricas.py` | HECHO |
| H1.S1.M3 | Contratos y procedimientos | Todo procedimiento tiene sus secciones | `comun-pruebas` | HECHO |
