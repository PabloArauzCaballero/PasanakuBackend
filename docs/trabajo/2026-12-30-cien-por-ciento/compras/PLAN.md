# Plan — Lote `compras` (cien por ciento)

- Fecha: 2026-12-30 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-28-octava-rescate`
- Resultado observable: quien compró ve en la app el reclamo del negocio, contesta, y la decisión de dos personas mueve la plata.
- Kill-test: la app contesta y la respuesta no llega al ticket de soporte, o la compra no muestra cómo terminó.

## Alcance
- IN: las filas pendientes de `e4-app-marketplace`, `e5-soporte`, `e7-kyp-proveedores` y `octava-rescate`.
- OUT: código de `garantia`, `aportes`, `tarifas` (solo se corrieron sus pruebas), ERP nuevo, encender interruptores, el servidor de TEST.
- Ambigüedades: ver «Preguntas» en el REPORTE.

## H1 — Las filas del lote quedan cerradas con prueba
**CA:** dado cada fila pendiente, cuando se corre su DoD, entonces queda HECHO, DESCARTADO con decisión, o con el paso que falta.
**DoD:** salidas en la carpeta `evidencia/` de cada plan. **Estado:** A MEDIAS (M17)

### H1.S1 — Una fila por renglón
**CA:** ídem. **DoD:** ídem. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `octava` M11 · reclamo de quien compra, servidor y app | la compra muestra el reclamo y acepta la respuesta | `*CU162*`, `flutter test test/alianzas`, recorrido | HECHO |
| H1.S1.M2 | `octava` M12 · resuelto y rechazos en la app | decidido y sin moverse se explica; cada 409 tiene texto | `flutter test test/alianzas/reclamo_test.dart` | HECHO |
| H1.S1.M3 | `e4` H7.S1.M2 · contra el contrato y el servidor | la respuesta llega a soporte | `evidencia/recorrido_reclamo.py --app` | HECHO |
| H1.S1.M4 | `e5` H7.S2.M5 · publicidad y núcleo reales, con el dinero | devuelve y paga, con el asiento cuadrado | `evidencia/recorrido_reclamo.py` | HECHO |
| H1.S1.M5 | `e5` H6.S1.M7 · «mis reclamos» | lo ajeno no se ve | `*CU52MisReclamos*`, `*ReclamoPropio*`, `mis_reclamos_test.dart` | HECHO |
| H1.S1.M6 | `e7` H4.S1.M1 · asistente del negocio con teclado | se recorre entero sin ratón | `playwright test alta-con-teclado.e2e.ts` | HECHO |
| H1.S1.M7 | `octava` M19 · axe del tablero | pasa sin reintentos | `playwright test accesibilidad.e2e.ts --repeat-each=5` | HECHO |
| H1.S1.M8 | `octava` M21 · anular factura | dos personas y apagado | `*AnulacionDeFactura*` | HECHO |
| H1.S1.M9 | `octava` M20 · retirar `CU21EmitirOrdenDeCobro` | la orden sale sin comisión | `*Orden*` de `aportes` | DESCARTADO · decisión del dueño del 2026-12-30 |
| H1.S1.M10 | `octava` M17 · SBOM aunque falle el escaneo | se ve en una corrida de CI con el escaneo en rojo | historial de Actions | A MEDIAS · el cambio está; ese rojo no ocurrió todavía |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La respuesta se publica sin que el dinero cambie de estado | promesa falsa | la respuesta no mueve plata; la decisión sigue siendo de dos personas |
