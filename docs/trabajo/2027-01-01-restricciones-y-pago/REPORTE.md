> **AVANCE: 7 / 7 — 100 %.**

# Reporte — restricciones y último pago (CU-27)

- Fecha: 2027-01-02 · Plan: [PLAN.md](./PLAN.md) · Ramas: claude/f1-levantar-ajustes-20270101 (PR #1306) y
  claude/f1-cierre-restricciones-20270102 (PR #1308)
- Peldaño: REGRESSION_VERIFIED en CI sobre 4889227790 (#1306) y c58892b6fe (#1308).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M4 | Restringir y pagar no se traban ni se cruzan | `gh pr checks 1306` | todos los trabajos aplicables en verde |
| H1.S2.M1 | `puede` con dos filas, origen que no es de cobranza, nivel sin depender del orden | `gh pr checks 1308` | PASS |
| H1.S2.M2 | Pruebas de candado que fallan sin él | corrida 53251833669 de Actions | con candado PASS; vaciado, «3 tests completed, 3 failed» |
| H1.S2.M3 | CU-27 dice qué va en fila por persona y qué no | `gh pr checks 1308` (criterios) | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
Corridas de GitHub Actions de los PR #1306 y #1308, y 53251833669 (flujo temporal, borrado con su rama).

## No cubierto
Atraso sin fila de deuda ya pagado: se puede seguir restringiendo (no consta el pago). Duplicados ya guardados: no se limpian.

## Desvíos del plan
Ninguno.

## Riesgos residuales
Orden de candados persona y después expediente.

## Decisiones y ambigüedades
Con varias vigentes se informa el nivel más severo (a confirmar con el dueño). Sin índice único. El levantamiento a mano y el del
expediente resuelto a favor no toman el candado por persona: escritura condicionada que solo quita filas, y tomarlo con el
candado del expediente ya puesto invertiría el orden (riesgo de interbloqueo).
