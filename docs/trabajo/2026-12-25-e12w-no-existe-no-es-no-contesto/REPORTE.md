# Reporte — «No existe» no es lo mismo que «no contestó» (condición 182)

> **AVANCE: 7 / 7 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h26` · Destino: PRODUCCIÓN
- Peldaño de evidencia alcanzado: `TESTED`. Los dos servicios se probaron contra el pacto, no uno contra el otro.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `aportes` contesta 404 `AP-CU21-20` cuando la obligación no está; antes salía vacío, contra su propio contrato | `:servicios:aportes:webTest` | PASS |
| H1.S1.M2 | `garantia` solo cree ese código; cualquier otro 404 es «no contestó» | `ObligacionesEnMoraPorHttpTest` | PASS |
| H1.S1.M3 | Con un 404 ambiguo el aviso de mora queda para el reintento y, cuando `aportes` contesta, se abre un solo expediente | `CU25AvisoViejoTest` | PASS |
| H1.S2.M1 | Tres respuestas sobre el reclamo: procede, frena, no se supo | `EfectoDeReclamosPorHttpTest` | PASS |
| H1.S2.M2 | «No se supo» es 503 `AP-CU27-09` con `Retry-After`; no se restringe a nadie | `CU27ReclamoEnCursoTest`, `IncumplimientosControllerWebTest` | PASS |
| H1.S3.M1 | aportes 4.9.0, garantia 5.6.0 y los tres casos de uso | `verificar_criterios.py`, `verificar_boveda.py` | Sin divergencias |
| H1.S3.M2 | Generados al día | `scripts/regenerar.sh` | La segunda corrida no cambia nada |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt): la prueba nueva falla con el comportamiento anterior y pasa con el arreglo. Sin cambio visual.

## No cubierto
- `garantia` y `aportes` hablando entre sí por la red, y el mensaje que agota sus reintentos en Kafka real.

## Desvíos del plan
- `ObligacionesEnMoraPorHttpTest` tomaba un 404 vacío como «no existe»: era la falla. Ahora usa el cuerpo del pacto, y el vacío pasó a los casos inválidos.
- CU-26 y CU-27 no nombraban `AP-CU26-08` ni `AP-CU27-08`, que el código ya emitía; se agregaron porque los números tienen que ser correlativos.

## Riesgos residuales
- **Orden de despliegue:** `aportes` primero. Con `garantia` nueva y `aportes` vieja, un aviso de una cuota inexistente se reintenta y termina en la cola de fallidos (ALR-03); no se acusa ni se descarta a nadie.
- **El mismo patrón en otros clientes, sin tocar.** Leen un 404 cualquiera como «no existe»: `cumplimiento/ConsumoDeLimitesPorHttp:76`, `publicidad/CuentaDelNegocioPorHttp:51`, `publicidad/AccesosDeIdentidadPorHttp:85,146,189`, `nucleo-financiero/HechosPorHttp:73` y `grupos/PersonasPorHttp:49`. Por lo que se lee en ellos, niegan o piden un dato; ninguno da una deuda por saldada.

## Decisiones y ambigüedades
- `AP-CU26-09` queda reservado: la ejecución del aval está retirada (410).
- Efecto en dinero: ninguno. No se generan asientos ni cambia un importe; se evita cerrar en falso el camino de una cuota que se debe.
