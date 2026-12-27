# Plan — El cierre de mes sella lo que tiene el libro

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Predecesor: `2026-12-25-e14-erp-comercial`
- Resultado observable: el total sellado de un mes cerrado es igual al del libro, aunque entren asientos durante el cierre.
- Kill-test: un asiento sin confirmar cuando empieza el cierre tiene que estar en el total o quedar fuera de los dos.

## Alcance
- IN: cierre del período (CU-100), su regla R-CTB-17, el bloqueo del período al asentar, y la pantalla de períodos.
- OUT: asientos sin período y su ubicación (E15), compras y pagos (`2026-12-25-e14-erp-comercial`), reabrir períodos.
- Ambigüedades registradas: un mes se cierra después de su último día; supuesto a confirmar con Contabilidad.

## H1 — Cerrar en tres pasos
**CA:** Dado un mes con asientos entrando, cuando Contabilidad lo cierra, entonces el total sellado es el del libro.
**DoD:** suites de `erp` y `nucleo-financiero` en verde, humo sin FALLA y capturas miradas. **Estado:** HECHO

### H1.S1 — Servidor, base y pantalla
**CA:** ningún asiento queda en el mes sin estar en su total. **DoD:** `evidencia/salidas.txt`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Tomar el mes, leer los totales y sellarlos | Si algo falla, vuelve a ABIERTO; si se corta, se retoma | `:servicios:erp:integrationTest --tests '*CU100*'` → verde | HECHO |
| H1.S1.M2 | Bloquear el período al asentar | Asiento en curso → el cierre lo espera, con los roles reales | `--tests '*CU100AsientoEnCurso*'` → verde; sin el bloqueo, rojo | HECHO |
| H1.S1.M3 | Error propio si el libro tiene asientos sin período | AP-CU100-10, no un 500 | `:servicios:erp:test` → verde | HECHO |
| H1.S1.M4 | Mostrar «En cierre» y desde cuándo se puede cerrar | El mes de hoy no ofrece cerrarse | vitest y Playwright → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| E15 cambia la misma función de la base | Choque al integrar | Misma línea de bloqueo en las dos ramas |
