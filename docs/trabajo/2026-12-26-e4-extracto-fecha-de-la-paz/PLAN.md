# Plan — El extracto usa el día de La Paz

- Fecha: 2026-12-26 · Repos afectados: PasanakuBackend (app Flutter) · Predecesor: `2026-12-25-e4-prueba-por-pantalla`
- Resultado observable: quien mira su extracto desde otro huso ve «Este mes» sin error, y un período imposible se explica.
- Kill-test: teléfono en UTC a las 01:30, tocar «Este mes» y leer hasta qué día se pide.

## Alcance
- IN: la elección del período y los rechazos `AP-CU15-04` y `AP-CU15-10` en la pantalla del extracto. Lo cedió E15.
- OUT: el servidor y el texto del cierre que no cuadra (E15).
- Ambigüedades: ninguna.

## H1 — El período se entiende
**CA:** Dado un teléfono en cualquier huso, cuando pide «Este mes», entonces llega hasta hoy en La Paz. **DoD:** pruebas, suite y goldens. **Estado:** HECHO

### H1.S1 — Fecha y rechazos
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | «Este mes», «Mes pasado» y el calendario parten del día de La Paz | Tres horas de borde piden la fecha correcta | `flutter test test/widget/pantalla_extracto_test.dart` → verde | HECHO |
| H1.S1.M2 | `AP-CU15-04` y `AP-CU15-10` piden otras fechas, sin «Volver a intentar» | Texto propio y sin reintento | la misma | HECHO |
| H1.S1.M3 | El calendario abre en el mes de hoy en La Paz (P2 de R2) | Con el teléfono en otro día no abre cinco años atrás | la misma, con `TZ` en UTC, Tokio y La Paz | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El reloj del teléfono está mal puesto | Puede pedir de más | El rechazo ya se explica |
