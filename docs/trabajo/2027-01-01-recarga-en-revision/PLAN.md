# Plan — una recarga cobrada y en revisión no invita a pagar de nuevo

- Fecha: 2027-01-01 · Rama: claude/f1-recarga-en-revision-20270101 (desde dev) · Predecesor: CU-174
- Resultado observable: quien pagó una recarga que quedó en revisión abre esa orden y no ve QR ni cómo pagar; ve que su
  pago llegó y que no pague de nuevo. El aviso abre esa recarga.
- Kill-test: abrir una orden con un pago sin acreditar pendiente y encontrar el QR.

## Alcance
- IN: campo opcional `cobroRecibido` en la orden (solo el titular), pantalla de la orden, ruta del aviso de
  «recarga sin acreditar» (bandeja y push).
- OUT: estados de la orden, asientos, mayor, qué se hace con un importe distinto (lo decide el dueño), crear recargas
  nuevas (no se bloquean).
- Ambigüedad: importe distinto al de la orden. Supuesto: se muestra lo que llegó, porque el aviso al titular ya lo
  dice. Confirmar: dueño.

## H1 — La orden cobrada no se puede pagar dos veces
**CA:** Dado un pago recibido sin acreditar, cuando el titular abre la orden, entonces no hay forma de volver a pagarla
desde ahí y se lee que está en revisión.
**DoD:** CI del PR en verde. **Estado:** HECHO

### H1.S1 — Servidor y app
**CA:** el de H1. **DoD:** el de H1. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El servidor informa el cobro y no manda QR en revisión | Solo el titular lo ve | `CU174CobroRecibidoEnLaOrdenTest`, `CobroRecibidoTest`, `RecargaPorIdWebTest` en CI | HECHO |
| H1.S1.M2 | La consulta es coherente mientras entra el pago | Nunca «en revisión» con QR | prueba de 40 consultas contra un pago, en CI | HECHO |
| H1.S1.M3 | La app muestra «en revisión», resuelta o lo de siempre | Sin QR ni botones en revisión | `recarga_en_revision_test.dart` en CI | HECHO |
| H1.S1.M4 | El aviso abre esa recarga | Bandeja y push con la ruta de la orden | `CU80AvisoDeRecargaEnRevisionTest`, `ruta_del_aviso_test.dart` en CI | HECHO |
| H1.S1.M5 | Lo acreditado nunca se cuenta como «no cobrado» (revisión del PR) | Los tres casos de la revisión no invitan a pagar | `CobroRecibidoTest`, `recarga_en_revision_test.dart` en la CI del PR #1304 | HECHO |
| H1.S1.M6 | Sin QR también con lo acreditado; monedas sin sumar; la vista en revisión se actualiza sola | Con un fin | `CU174ResolucionEntreDosPersonasTest`, `recarga_en_revision_test.dart` en la CI del PR #1304 | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| App vieja | No conoce el campo ni la ruta nueva del aviso | Ignora el campo; queda como hoy |
| En la Mac no se compila ni prueba | Los rojos se ven tarde | Todo se verifica en GitHub Actions |
