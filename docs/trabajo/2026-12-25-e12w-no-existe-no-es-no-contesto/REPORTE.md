# Reporte — «No existe» no es lo mismo que «no contestó» (condición 182)

> **AVANCE: 7 / 7 — 100 %.**

- Fecha: 2026-12-28 (trabajo original del 2026-12-25) · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-recorridos-20261227`
- Peldaño de evidencia alcanzado: `TESTED` para H1.S1 y H1.S2; H1.S3 sin verificar en esta rama.
- Traído de `edd70ada14`; aquí quedó en aportes 4.17.0 y garantia 5.9.0.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `aportes` contesta 404 `AP-CU21-20` cuando la obligación no está | `:servicios:aportes:webTest` | PASS |
| H1.S1.M2 | `garantia` solo cree ese código; otro 404 es «no contestó» | `ObligacionesEnMoraPorHttpTest` | PASS |
| H1.S1.M3 | Con un 404 ambiguo el aviso de mora queda para el reintento | `CU25AvisoViejoTest` | PASS |
| H1.S2.M1 | Tres respuestas sobre el reclamo: procede, frena, no se supo | `EfectoDeReclamosPorHttpTest` | PASS |
| H1.S2.M2 | «No se supo» es 503 `AP-CU27-09` con `Retry-After` | `CU27ReclamoEnCursoTest`, `IncumplimientosControllerWebTest` | PASS |

Salida: [bloque-1.txt](../2026-12-28-octava-rescate/evidencia/bloque-1.txt).

## A medias
ninguna

## Pendiente
ninguna

## Cierre del 2026-12-30 (rama `claude/cien-avisos-20261230`)
H1.S3: verificador y regeneración en verde.

## Evidencia
La de arriba. Sin cambio visual. La `evidencia/pruebas.txt` del trabajo original no se trajo.

## No cubierto
`garantia` y `aportes` hablando entre sí por la red, y los reintentos con Kafka real.

## Desvíos del plan
La prueba del aviso viejo se adaptó: la rama ya deja la mora en espera en lugar de lanzar un error.

## Riesgos residuales
- Orden de despliegue: `aportes` antes que `garantia`.
- Otros clientes no se revisaron en este trabajo.

## Decisiones y ambigüedades
- Efecto en dinero: ninguno; no cambia ningún importe ni asiento.
