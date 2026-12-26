# Plan — Una entrada inválida se contesta como inválida, en todas las operaciones

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-25-t1-tipo-de-respuesta`
- Resultado observable: lo que un cliente manda mal es un 4xx con su código, en las operaciones de los 17 servicios.
- Kill-test: `ArranqueYRecorridoDelContratoTest` en rojo en cualquier servicio.

## Alcance
- IN: plataforma (lectura de cuerpos, fechas y archivos), los lugares puntuales de cinco servicios y la prueba que recorre cada contrato.
- OUT: lo que cada operación hace con datos válidos.

## H1 — El contrato entero, sin errores del servidor por entradas inválidas
**CA:** Dada cualquier operación del contrato, cuando recibe una entrada inválida, entonces contesta 4xx. **DoD:** la prueba de
recorrido en verde en los 17 servicios y sabotajes en rojo. **Estado:** HECHO

### H1.S1 — Plataforma y servicios
**CA:** cada pieza rechaza lo suyo. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Lectura de cuerpos, fechas y archivos | 400 `AP-VAL-02`, 413 `AP-VAL-02` | `gradlew :plataforma:comun-web:webTest` → verde | HECHO |
| H1.S1.M2 | Lugares puntuales y contratos | el recorrido de ese servicio | `gradlew integrationTest --tests '*ArranqueYRecorrido*'` → verde | HECHO |
| H1.S1.M3 | Prueba que recorre el contrato, en los 17 | una operación nueva entra sola | `gradlew integrationTest --tests '*ArranqueYRecorrido*'` → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Rechazar algo que hoy se acepta | un cliente deja de poder operar | sólo se rechaza lo que el contrato ya no admite |
| La prueba ensucia la base de las demás | fallas intermitentes | base propia (`BaseDePrueba.otraBase`) |
