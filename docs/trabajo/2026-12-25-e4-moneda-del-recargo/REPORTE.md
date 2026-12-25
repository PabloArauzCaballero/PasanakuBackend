# Reporte — El tope del recargo por mora dice en qué moneda está (condición 156)

> **AVANCE: 3 / 3 — 100,0 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h9`
- Peldaño: `TESTED`. Falta el CI, la revisión y verlo con el servicio levantado.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `politica_mora.moneda`; la política sembrada queda en BOB y una nueva sin moneda se rechaza | aplicar el esquema en base nueva y existente | PASS, 0 diferencias |
| H1.S1.M2 | El cálculo falla con monedas distintas, no convierte | `RecargoDeMoraTest` | PASS |
| H1.S1.M3 | Esa cuota queda sin recargo y las demás siguen | `CU21RecargosDiariosTest` | PASS; con el código anterior falla |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- [`evidencia/pruebas.txt`](./evidencia/pruebas.txt)
- Artifact de capturas: ninguno, sin cambio visual.
- Regla 91.6: no cambian los importes en bolivianos ni se agrega un movimiento. Reversa e idempotencia son las de antes (un recargo por cuota, `dosCorridasElMismoDia`).

## No cubierto
- El trabajo diario con el servicio levantado. CI.

## Desvíos del plan
- `ObligacionRepositorio` llegó a 300 líneas, el límite del repo: se acortó `politicaDe` sin cambiar lo que hace.

## Riesgos residuales
- Un grupo en dólares no tiene recargo por mora hasta que exista una política en dólares. Se registra en el log.
- Si alguien cambió a mano el valor o el tope de la política global, no se completa sola: queda sin moneda y sin recargos hasta cargarla. Antes de desplegar en cada ambiente hay que correr `despliegue/diagnosticos/politicas_de_mora_sin_moneda.sql`: dice SEGUIR o PARAR (P2 de R5). En TEST y producción **no se corrió**.

## Decisiones y ambigüedades
- El tope sembrado de 100 se toma como bolivianos. A confirmar con Pablo.
