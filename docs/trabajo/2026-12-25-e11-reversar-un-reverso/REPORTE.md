> **AVANCE: 8 / 9 — 88,9 %.**

# Reporte — Reversar el reverso de una cuota se rechaza con texto claro (E11, condición 178)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h17` (sobre `-h14`)
- Peldaño de evidencia alcanzado: `TESTED`, en cada servicio con PostgreSQL. No se corrieron los servicios juntos.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Deshacer el reverso de una cuota, o el de su reembolso, se rechaza con AP-CU14-01 y dice qué hacer, al pedir y al autorizar. Saldos, asientos y avisos quedan iguales | `*CU14ReversoDeUnReverso*` | PASS |
| H1.S1.M2 | Deshacer el reverso de otro movimiento sigue andando, con su asiento | `*CU14ContraAsientoBordes*` | PASS |
| H1.S1.M3 | Ninguna reversa automática usa este camino: solo un operador | `evidencia/regresion.txt` | PASS |
| H1.S1.M4 | Si llega un aviso así de un núcleo de antes, la cuota no cambia y queda una fila para operaciones | `*CU19ReversaDelPago*` | PASS |
| H1.S1.M5 | Quien aprobó un reembolso que la reversa cerró, si reintenta, ya no ve «ejecutado»: ve que el pago se reversó | `*CU19ReversaDelPago*` | PASS |
| H1.S1.M7 | Dos reversos que llegan al revés no dejan un caso falso para operaciones | `*CU19ReversaDelPago*` | PASS |
| H1.S1.M9 | La base también lo frena (R-BIL-53). El esquema aplica dos veces con un caso viejo adentro, que queda como estaba | `*CU14ReversoDeUnReverso*`, `evidencia/regresion.txt` | PASS |
| H1.S1.M6 | Regresión: `aportes` 699 y `nucleo-financiero` 1350 | suites completas | PASS, 0 fallos |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M8 | TODO | El turno de F1 para abrir el PR, y la revisión de R1 |

## Evidencia
- `evidencia/regresion.txt`. Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- Los servicios juntos, y `aportes` apagado mientras se reversa y encendido después: se le pide a T2 en su corrida.

## Desvíos del plan
- El plan decía AP-CU14-13. Quedó AP-CU14-01, que ya significa «no se reversa»: los números del 08 al 12 son de otra rama y la
  numeración tiene que ser correlativa.
- Se sumó H1.S1.M7, una observación de R1, y H1.S1.M9, un pedido de R5.

## Riesgos residuales
- Lo que ya se haya deshecho antes de esta regla no se corrige solo: `evidencia/reversos-de-cuotas-deshechos.sql` lo cuenta.
- No hay una pantalla de reembolsos: quien lo autorizó se entera si reintenta, o por la bitácora.

## Decisiones y ambigüedades
- Compras, recargas e inversiones se siguen pudiendo deshacer: no tienen una cuota detrás. A confirmar con la orquestadora.
- La solución completa, que la cuota vuelva a quedar pagada, queda para la segunda pasada.
