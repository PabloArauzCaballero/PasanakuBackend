> **AVANCE: 3 / 3 — 100 %.**

# Reporte — Varios toques al pagar la cuota no dicen «no te alcanza»

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h29` (sobre #1052)
- Peldaño: `TESTED`, por HTTP dentro del servicio, con PostgreSQL y el rol real; el saldo lo contesta un doble.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El cruce se reproduce sin azar: otro toque paga justo mientras este pregunta el saldo | `*CU21TocarVariasVeces*` sin el arreglo | FALLA, como se esperaba (`evidencia/rojo.txt`) |
| H1.S1.M2 | Misma clave: el mismo pago. Otra clave: AP-CU21-18, ya está en proceso. A quien no le alcanza se le sigue diciendo | `*CU21TocarVariasVeces*`, `*CU21PagoEnProceso*` | PASS |
| H1.S1.M3 | Regresión de `aportes` y barrido del repo | corredores, `testBarrido` | 0 fallas |

## A medias
ninguna

## Pendiente
ninguna

## Dinero (regla 91.6)
| Punto | Respuesta |
|---|---|
| Asientos | No cambian: antes y después se cobra una sola vez |
| Idempotencia | La misma clave devuelve el pago original |
| Cuadre, reversa, redondeo | No cambian: solo se corrige la respuesta al segundo toque |

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt) y [evidencia/rojo.txt](./evidencia/rojo.txt). Sin cambio visual.

## No cubierto
- Los seis toques con los servicios reales: los repite T2.

## Desvíos del plan
ninguno

## Riesgos residuales y deuda
ninguno

## Decisiones y ambigüedades
ninguna
