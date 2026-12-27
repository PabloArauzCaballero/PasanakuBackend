# Plan — La respuesta de la declaración PEP trae solo el identificador (CU-03, E18)

- Fecha: 2026-12-25 · Repos afectados: este · Rama: `claude/e18-respuesta-pep-20261225`, sobre 1c25e8e20 · Predecesor: CU-03
- Resultado observable: quien declara recibe la confirmación con su identificador, igual en todos los casos.
- Kill-test: declarar dos veces con resultados internos distintos y comparar las respuestas.

## Alcance
- IN: la respuesta de `declararPep` y su contrato (cumplimiento 3.4.0).
- OUT: evitar duplicados al reintentar y consultar la ya hecha (quedan para PRODUCCIÓN).

## H1 — Respuesta mínima
**CA:** Dada una persona que declara, cuando el servidor contesta, entonces recibe solo el identificador.
**DoD:** suites de cumplimiento y controles en verde. **Estado:** HECHO

### H1.S1 — Contrato y servicio
**CA:** la respuesta es la misma en todos los casos. **DoD:** prueba dirigida. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Dejar vacíos los dos campos de análisis interno, opcionales en el contrato | La respuesta es idéntica con cualquier resultado interno | `:servicios:cumplimiento:webTest --tests '*AmbitoDeLaPersona*'` → verde | HECHO |
