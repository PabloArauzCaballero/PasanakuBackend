# Plan — Lo apartado para una inversión lo libera solo el servicio de inversiones (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: #1091, de donde salió, y la revisión de R5
- Resultado observable: si el aliado rechaza una inversión, la plata apartada vuelve a la persona aunque la app esté cerrada.
- Kill-test: pedir la liberación por HTTP como la persona. Si no da 403, no sirve.

## Alcance
- IN: la ruta `POST /billetera/retenciones/{id}/cierre`, su contrato y su pacto, y quién la firma en `inversiones`.
- OUT: la regla en la base (condición 130, D1); los demás flujos que cierran retenciones.
- Ambigüedades registradas: ninguna de negocio.

## H1 — Cada retención la cierra quien la puso
**CA:** Dada una orden que no se hizo, cuando inversiones libera, entonces el saldo vuelve una sola vez; y cuando lo pide la
persona, entonces recibe 403 y sigue apartado.
**DoD:** integración y contrato de los dos servicios en verde. **Estado:** HECHO

### H1.S1 — Los dos lados
**CA:** productor y consumidor cumplen el mismo pacto. **DoD:** las cuatro microtareas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | La ruta es solo de `SERVICIO_INVERSIONES` | La persona recibe 403 con cualquier motivo | `:servicios:nucleo-financiero:integrationTest --tests '*CU13LiberacionDeInversion*'` | HECHO |
| H1.S1.M2 | Inversiones suelta solo lo suyo, y solo libera | Otro motivo, otra referencia o EJECUTADA: AP-CU13-05 | el mismo comando | HECHO |
| H1.S1.M3 | Inversiones firma como servicio | El pacto dice SERVICIO y los dos lados lo cumplen | `contractTest` de inversiones y `CU13PactoInversionesTest` | HECHO |
| H1.S1.M4 | Repetir no devuelve dos veces | Mismo 200, un solo evento | el comando de M1 | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Se despliega un servicio sin el otro | La liberación falla y se reintenta | Hoy tampoco funciona: ningún orden empeora |
