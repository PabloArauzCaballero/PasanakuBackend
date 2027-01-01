# Plan — Volver a enviar una entrega cuya orden fue rechazada

- Fecha: 2026-12-31 · Repos: PasanakuBackend · Predecesor: docs/trabajo/2026-12-31-final-recorridos (445c56277c)
- Resultado observable: el dueño puede decidir la regla del reenvío sabiendo qué hace hoy el servidor, con prueba; el aviso al
  beneficiario no promete un reenvío automático.
- Kill-test: una prueba del servicio que muestre qué pasa con la confirmación tardía antes y después de reenviar.

## Alcance
- IN: pruebas que fotografían el comportamiento actual, plantilla `ENTREGA_NO_ENVIADA`, pregunta para el dueño.
- OUT: cambiar el comportamiento del servidor; botón en el backoffice (ni apagado); contrato; esquema.
- Ambigüedad: regla del reenvío (DECISION_REQUIRED, dueño del producto).

## H1 — La decisión del reenvío queda lista para tomarse
**CA:** Dado lo que hace hoy el servidor, cuando el dueño lee el reporte, entonces tiene opciones, recomendación y qué habría que tocar.
**DoD:** prueba dirigida en verde y REPORTE.md.
**Estado:** A MEDIAS (el botón espera la decisión)

### H1.S1
**CA:** ídem H1. **DoD:** ídem H1. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Prueba de la confirmación tardía antes y después de reenviar, con asientos | Los dos órdenes quedan fotografiados | `./gradlew :servicios:entregas:integrationTest --tests '*CU28ConfirmacionTardiaTrasReenviarTest'` en verde | HECHO |
| H1.S1.M2 | Plantilla `ENTREGA_NO_ENVIADA` sin promesa de reenvío automático | Los tres canales dicen lo mismo que la app | `python3 scripts/generar_semillas.py` + `:servicios:notificaciones:test` | HECHO |
| H1.S1.M3 | Acción «Volver a enviar» en la bandeja de excepciones | Pide una persona con constancia, aprueba otra | `docs/trabajo/2027-01-01-reenvio-entrega/REPORTE.md` | HECHO (2027-01-01, opción B; PR #1293 con CI en verde, sin fusionar; apagado por defecto) |
| H1.S1.M4 | Pregunta para el dueño con opciones, recomendación y puntos a tocar | Está en REPORTE.md | lectura del REPORTE contra `archivo:línea` | HECHO |
| H1.S1.M5 | El texto nuevo sale como versión 2 y la 1 queda cerrada (pedido de la revisión) | En una base sembrada con dev y actualizada queda vigente solo la 2 y la segunda corrida no cambia nada | `evidencia/semilla-v2.txt` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Abrir un reenvío sin constancia del proveedor | Doble pago | No se abre sin decisión |
