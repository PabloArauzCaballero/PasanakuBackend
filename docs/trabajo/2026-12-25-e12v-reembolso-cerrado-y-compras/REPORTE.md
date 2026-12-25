> **AVANCE: 4 / 4 — 100 %.**

# Reporte — Avisar que un reembolso se cerró solo y en qué quedó una compra en confirmación

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h23`, encima de la corrida 4 (#1162)
- Peldaño: `TESTED` contra PostgreSQL real. Sin recorrido entre servicios

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | «Tu pago se devolvió a tu saldo, así que cerramos el pedido de reembolso. La cuota quedó pendiente.», a quien pagó | `PactoDelReembolsoCerradoTest` | PASS |
| H1.S1.M2 | Tres avisos a quien compró: en confirmación («No compres de nuevo»), confirmada y «no se hizo y no se te cobró» | `AvisosDeMovimientosRepositorioTest` | PASS |
| H1.S1.M3 | El reparto se prueba contra el pacto real de E11 | `LecturaDeMovimientosTest` | PASS |
| H1.S1.M4 | 648 pruebas de `notificaciones`, esquema, semillas y controles | [evidencia](./evidencia/salidas.txt) | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
[evidencia/salidas.txt](./evidencia/salidas.txt). Artifact de capturas: ninguno, sin cambio de pantallas.

- **Dinero (regla 91.6).** Solo avisa: no mueve ni calcula importes, y ningún texto nuevo los lleva.
- **Duplicado (regla 98.8).** El mismo hecho dos veces deja un solo aviso.

## No cubierto
- `aportes` y `publicidad` reales por Kafka; teléfonos y correos reales.
- Los avisos de compra corren contra un doble del pacto de E3 hasta que su rama entre.

## Desvíos del plan
ninguno

## Riesgos residuales
- Quien pagó recibe dos avisos cuando se reversa un pago con reembolso pedido: el de la reversa y el del pedido cerrado. Son dos hechos distintos y se dejó así.

## Decisiones y ambigüedades
- Los cuatro son obligatorios y van a la app y al teléfono, con el correo de respaldo, como los demás avisos de dinero.
