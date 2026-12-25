# Reporte — N1 · hilos de Kafka y arranque sin Kafka

> **AVANCE: 9 / 12 — 75,0 %.**

- Fecha: 2026-12-24 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/n1-hilos-kafka-20261224`
- Estado: **intermedio**, las pruebas completas del monorepo siguen corriendo.
- Peldaño: `TESTED` en `comun-mensajeria` (pruebas dirigidas) y en `testBarrido`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Prueba del cuelgue, roja sin arreglo | `:plataforma:comun-mensajeria:integrationTest --tests '*hilos*'` | `evidencia/antes-final.txt` |
| H1.S1.M2 | Oyentes y tareas en hilos de plataforma | ídem | PASS, `evidencia/verde.txt` |
| H1.S1.M3 | HTTP también sin hilos virtuales, 17 yml y generador | `evidencia/http-virtual-vs-plataforma.txt` | hecho |
| H1.S1.M4 | Control que cae al revertir un yml | `./gradlew testBarrido` | `evidencia/control-revertido.txt` |
| H2.S1.M1 | Prueba sin broker, roja con el mismo error de TEST | prueba `ArranqueSinKafkaTest` | `evidencia/antes-final.txt` |
| H2.S1.M2 · H2.S2.M1 · H2.S3.M1 | Arranca sin `kafka`, guarda, consume al volver, readiness UP | ídem | PASS, `evidencia/verde.txt` |
| H3.S1.M2 | ADR-076 | `python3 scripts/verificar_boveda.py` | TODO OK |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S1.M1 | TODO | Medir memoria cuando termine la corrida de pruebas (un build a la vez) |
| H3.S1.M3 | TODO | Fin de `test webTest integrationTest` |
| H3.S1.M4 | TODO | Cierre de este reporte y PR |

## Evidencia
Carpeta `evidencia/`.

## No cubierto
La regresión completa, la memoria y cualquier despliegue.

## Desvíos del plan
ADR numerado 076 (051 ya existía; 075 lo usa otra rama abierta).

## Riesgos residuales
La compensación de la JVM basta en el laboratorio: la prueba del cuelgue fija `maxPoolSize=1`.

## Decisiones y ambigüedades
Readiness no depende de Kafka (ADR-076, a confirmar por el dueño del repo).
