> **AVANCE: 2 / 2 — 100 %.**

# Reporte — El relevo conserva la causa de un envío vencido

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-relevo-causa-20261230`
- Peldaño: `TESTED` (PostgreSQL y Kafka reales en contenedores). Nada probado en TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Reproducido: con la espera vencida quedaba guardado «null» | `integrationTest` de la prueba nueva | [salida](./evidencia/relevo.txt) |
| H1.S1.M2 | Sin mensaje, se guarda el tipo de la excepción | suite de `comun-mensajeria` y `testBarrido` | PASS · [salida](./evidencia/relevo.txt) |

## A medias
ninguna

## Pendiente
ninguno de este plan. La lista de envíos fallidos sigue A MEDIAS en E10 (H4.S1.M1).

## Evidencia
- [relevo.txt](./evidencia/relevo.txt): rojo antes, verde después.

## No cubierto
- Los demás servicios no se ejecutaron: el cambio es de una línea en `comun-mensajeria`.
- TEST no se tocó. Las filas que ya tengan «null» no se corrigen.

## Desvíos del plan
El primer intento (tema con `min.insync.replicas=2` en un solo broker) no fallaba: Kafka limita ese mínimo a las réplicas que hay.
Se cambió a congelar el broker.

## Riesgos residuales
Ninguno identificado.

## Decisiones y ambigüedades
Se guarda el nombre completo de la clase de la excepción.
