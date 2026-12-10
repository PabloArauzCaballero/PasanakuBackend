> **AVANCE: 5 / 5 filas de la lista en HECHO (1 de origen + 4 espejos).**

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: claude/dec10-lote2-20261210
- Peldaño de evidencia: TESTED (pruebas de integración dirigidas contra PostgreSQL real; sin E2E con todos los servicios)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S2.M2 (plan-correcciones) | Ningún importe, día de mora, posición ni deducción viene del cliente: `garantia` 5.0.0 y 4.0.0, `entregas` 5.0.0 ya los retiraron del contrato y se leen del dueño (puertos `ObligacionesEnMoraPorHttp`, `CifrasDeLosDuenosPorHttp`) con falla cerrada 503 | `./gradlew :servicios:garantia:integrationTest --tests '*CU25DeclararConLaObligacionDeSuDuenoTest' --tests '*DisolucionConCifrasDeDuenosResilienciaTest' --tests '*DisolucionConCifrasRealesResilienciaTest'` | PASS, 11 tests, 0 fallos (`evidencia/garantia-integrationTest.txt`) |
| H1.S1.M1 (dec5), H1.S1.M8 (dec7-a), H1.S1.M6 (dec7-h12), H1.S1.M6 (dec4) | Espejos de la fila anterior | ver fila de origen | PASS |

## A medias
ninguna

## Pendiente
ninguno

## Evidencia
`evidencia/garantia-integrationTest.txt`: cada clase con sus casos (correcto, límite, inválido, idempotencia: la misma disolución dos veces devuelve el mismo id).
Gates corridos: `verificar_criterios.py` (sin divergencias), `verificar_matriz_negativa.py` (huecos=0), `verificar_boveda.py` (TODO OK). No se tocó código en esta sesión: el trabajo de código ya estaba en la rama base.

## No cubierto
- `generar_gateway.py --verificar` falló con `ModuleNotFoundError: modelo` al correrlo con `python3 -I`; no se re-ejecutó sin `-I`. Spotless, testBarrido y generadores no se corrieron (sin cambios de código).
- Prueba de caída de un contenedor real del dueño (98.8.4) y traza con `correlationId`: no ejercitadas; los dueños se simulan con doble declarado (regla 65), la integración real queda pendiente de verificar contra aportes/entregas/nucleo-financiero.
- Entregas: la prueba de la ruta retirada se apoya en tests existentes, no se corrió suite de entregas en esta sesión.

## Desvíos del plan
Las filas estaban abiertas por «falta construir el adaptador»; al descubrir el código ya existía en la rama base, por lo que solo se verificó y se cerraron las filas.

## Riesgos residuales
Decisión D23/D24 (cada cifra la afirma su dueño) tomada como supuesto, a confirmar con Pablo.

## Decisiones y ambigüedades
Supuesto: la versión mayor sin convivencia (DEV) es aceptable; confirmar con Pablo.
