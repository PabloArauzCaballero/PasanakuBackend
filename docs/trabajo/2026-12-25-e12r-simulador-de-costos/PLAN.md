# Plan — El simulador de costos deja de mostrar un costo falso (condición 145)

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Predecesor: ninguno (lo encontró E1 en #1121)
- Resultado observable: `/tarifas` cotiza operaciones que existen en el tarifario y, si no puede, dice que no pudo
- Kill-test: elegir «Cobrar mi turno» y leer que no tiene comisión

## Alcance
- IN: `apps/web/src/app/verificadores/simulador-de-costos.ts`, sus operaciones y sus pruebas
- OUT: el cálculo, el tarifario y el contrato de `tarifas` (E1)
- Ambigüedades registradas: la cotización exige sesión y la landing no la tiene; ver hallazgos

## Hallazgos
- `ENTREGA_FONDO`, `ORDEN_RECARGA` y `ORDEN_RETIRO` son tipos de **referencia**, no hechos del tarifario. Los hechos son `ENTREGA_FONDO_ACREDITADA`, `RECARGA_ACREDITADA` y `RETIRO_EJECUTADO`.
- `POST /comisiones/cotizaciones` pide `BILLETERA_OPERAR` y `tarifas` no tiene rutas públicas: a un visitante le responde 401 con cualquier hecho.
- La app, el portal y el backoffice no repiten la lista: cotizan por `nucleo-financiero`.

## H1 — Cotizar lo que existe y decir la verdad cuando falla
**CA:** nunca se lee un costo que no salió del tarifario. **DoD:** la tabla. **Estado:** HECHO
### H1.S1 — Pantalla
**CA:** cuatro estados, tres tamaños, dos temas. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Hechos reales, con control contra el catálogo | un hecho que no está en la semilla falla | `operaciones-cotizables.spec.ts` → verde | HECHO |
| H1.S1.M2 | Error honesto y monto validado | sin tarifa, sin sesión o sin respuesta: «No pudimos calcularlo ahora» | `simulador-de-costos.spec.ts` y `.a11y.spec.ts` → verde | HECHO |
| H1.S1.M3 | Prueba visual | se ve bien en tres tamaños y dos temas | capturas miradas | HECHO |
### H1.S2 — Que un visitante no lea algo falso
**CA:** la página, las preguntas y el tutorial no prometen un cotizador que no contesta. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Verificar en la app que el costo se ve antes de confirmar | cada frase apunta a la pantalla que la cumple | lectura de `apps/movil` y `servicios/entregas`, citada en el reporte | HECHO |
| H1.S2.M2 | Texto en `/tarifas`, preguntas, tutorial y descripción | sin importes, sin pedidos al tarifario | `playwright test tarifas` → verde | HECHO |
| H1.S2.M3 | Volver a encender el simulador | un visitante ve un costo real | recorrido del simulador → verde | HECHO |

H1.S2.M3 espera la consulta pública de solo lectura de E1 (condición 146). Está en #1131 y todavía no en `dev`; va a PRODUCCIÓN después de TEST.
SIMULACION-65: aceptado|limite|invalido. El componente se probó contra un doble del contrato, en `apps/web/src/app/verificadores/simulador-de-costos.spec.ts` y `operaciones-cotizables.spec.ts`:
**Aceptado:** «con costo: muestra lo que contestó el tarifario, sin recalcularlo». **Límite:** «solo dice que no tiene costo si el tarifario contestó un total de cero» y los montos 0.01 y 999999999999.99. **Inválido:** el tarifario responde 401, 422 o 503, «sin respuesta: dice que no pudo» y «monto inválido».

Cambio de plan: el alcance inicial dejaba el simulador en la página. La orquestadora decidió el texto para TEST.

## Cierre 2026-12-27 (rama `claude/f1-cierre-ramas-20261227`)
Encendido en /tarifas para cargar y retirar saldo. Web: 139 unitarias, 13 de accesibilidad y 29 e2e en verde, capturas miradas. El recorrido usa un doble del gateway; el endpoint público se probó aparte (CU30SimulacionPublicaTest). Falta recorrerlo en un ambiente levantado.
