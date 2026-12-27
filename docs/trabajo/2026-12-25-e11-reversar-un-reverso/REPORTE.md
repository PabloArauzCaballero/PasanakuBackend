> **AVANCE: 10 / 12 — 83,3 %.** Una fila descartada y una pendiente.

# Reporte — Un reverso no se deshace, y el rechazo dice qué hacer (E11, condición 178)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h17` (sobre `-h14`, #1159)
- Peldaño de evidencia alcanzado: `TESTED`, en cada servicio con PostgreSQL. No se corrieron los servicios juntos.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 y M10 | Deshacer un reverso se rechaza al pedir y al autorizar, sea de una cuota, un reembolso, un retiro, una recarga o cualquier otro tipo que admite la base. Saldos, asientos y avisos quedan iguales | `*CU14ReversoDeUnReverso*`, `*CU148MayorDelSocio*`, `*CU14ReversoDeInversion*` | PASS |
| H1.S1.M11 | El texto dice qué hacer: registrar la operación, pagar la cuota o pedir el reembolso de nuevo. Si un reverso ya se había deshecho antes de la regla, avisa que la operación sigue en pie y que la revisa Operaciones | `*CU14ReversoDeUnReverso*` | PASS |
| H1.S1.M9 y M12 | La base también lo frena (R-BIL-53), al agregar un reverso y al cambiarle el original. Los que ya existan no impiden aplicar el esquema | `*CU14ReversoDeUnReverso*`, `evidencia/regresion.txt` | PASS |
| H1.S1.M3 | Ninguna reversa automática usa este camino: solo un operador | `evidencia/regresion.txt` | PASS |
| H1.S1.M4 | Si llega un aviso así de un núcleo de antes, la cuota no cambia y queda una fila para operaciones | `*CU19ReversaDelPago*` | PASS |
| H1.S1.M5 | Quien aprobó un reembolso que la reversa cerró, si reintenta, ya no ve «ejecutado» | `*CU19ReversaDelPago*` | PASS |
| H1.S1.M7 | Dos reversos que llegan al revés no dejan un caso falso para operaciones | `*CU19ReversaDelPago*` | PASS |
| H1.S1.M6 | Regresión de los dos servicios | suites completas | PASS, 0 fallos |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M8 | TODO | La revisión de R5 y el turno de F1 |
| H1.S1.M2 | DESCARTADO | Permitía deshacer el reverso de lo que no fuera una cuota. R5 mostró que en retiros y compras el mayor no vuelve atrás |

## Evidencia
- `evidencia/regresion.txt`. Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- Los servicios juntos: se le pide a T2.
- De los demás tipos se probó el rechazo sobre una cadena de prueba, no con la operación completa. Alcanza porque se rechaza por ser un
  reverso, antes de mirar de qué era.

## Desvíos del plan
- La primera versión solo frenaba los reversos de cuotas. Se amplió por el P1 de R5 y la decisión de la orquestadora.
- El plan decía AP-CU14-13. Quedó AP-CU14-01, que ya significa «no se reversa».

## Riesgos residuales
- Lo que ya se haya deshecho antes de esta regla no se corrige solo: `evidencia/reversos-de-cuotas-deshechos.sql` cuenta los de cuotas.
- Un reverso hecho por error ya no tiene vuelta atrás automática: se registra la operación de nuevo, con otra clave.
- No hay una pantalla de reembolsos (condición 180).

## Decisiones y ambigüedades
- La lista de tipos que se pueden deshacer empieza vacía. Uno entra solo con una prueba de que billetera, libro y servicio dueño vuelven
  atrás juntos.
