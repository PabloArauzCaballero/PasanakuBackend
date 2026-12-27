> **AVANCE: 5 / 5 — 100 %.**

# Reporte — Saber cuándo se mandó un retiro al banco, y mostrárselo a Cumplimiento

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h46`, sobre `…-h38`
- Peldaño de evidencia alcanzado: `REGRESSION_VERIFIED` en el servidor, con PostgreSQL real. Sin cumplimiento llamando ni TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La hora ya está escrita cuando el banco recibe el pedido; al reenviar queda la última; sin mandar, vacía | `*CU11HoraDeEnvio*` | PASS |
| H1.S1.M2 | El esquema se aplica dos veces sobre base nueva y sobre la anterior, sin tocar filas | `base.sh`, verificación de deriva | PASS |
| H1.S1.M3 | Cumplimiento ve los mandados desde una hora, los que seguían en curso, los pagados después y los que no tienen hora; otro permiso, 403; mirar deja rastro | `*CU149RetirosEnviados*` | PASS |
| H1.S1.M5 | Los dos P3 de R1: una firma retirada queda en el rastro, y lo que se pregunta para firmar un lote tiene tope | `*QuienTieneParte*`, `*CU149FirmaConVinculo*` | PASS |
| H1.S1.M4 | Regresión de `nucleo-financiero`, `auditoria` y barrido | cinco corredores, `testBarrido` | PASS |

## A medias
ninguna

## Pendiente
ninguna de este plan. Fuera de él: la pantalla (E7).

## Dinero (regla 91.6)
Asientos, reversa y redondeo no cambian: es una hora y una lectura. Idempotencia: si la orden se cerró en el medio, no se manda. Cuadre: no aplica.

## Seguridad (regla 90.6)
- Amenaza: que alguien del negocio se entere de que lo están mirando, o que lo vea quien no decide casos.
- Control: `CUMPLIMIENTO_CASOS_DECIDIR`; el rastro va a `comun.bitacora_evento` y no al registro de accesos de una persona; no aparecen ni el motivo ni la cuenta de destino.
- Prueba: los 403 con otros tres permisos, sin rastro, y que nadie del negocio figura como afectado.
- Riesgo residual: la lectura muestra de más a propósito; decide una persona.

## Evidencia
- `evidencia/pruebas.txt`.
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- Con la pantalla, los servicios reales y TEST.
- `test:front` y `lint` sobre esta rama: se corren sobre la punta de más arriba, que incluye este contrato.
- Relojes desfasados más de 60 segundos entre servicios.

## Desvíos del plan
- La hora se iba a escribir al poner la orden en camino. E7 mostró que una orden puede quedar en camino sin haberse mandado: se escribe justo antes de cada pedido.

## Riesgos residuales
- Las órdenes mandadas antes de este cambio no tienen hora. Se muestran como «no se sabe».

## Decisiones y ambigüedades
- Ambigüedades: ninguna. El margen de 60 segundos lo eligió E7 y lo resta la pantalla.
