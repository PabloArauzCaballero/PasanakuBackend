> **AVANCE: 3 / 3 — 100,0 %.**

# Reporte — Una versión incompleta del tarifario no entra en vigencia

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h37` (sobre #1134)
- Peldaño: `TESTED` contra PostgreSQL real.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | A la versión le falta una operación que hoy se cobra: 422 AP-CU34-08, la nombra y sigue rigiendo la anterior. Con la tarifa puesta, entra | `*CU34Rechazos*` | PASS |
| H1.S1.M3 | Publicar otra encima de la incompleta no saltea el control: se compara con la que rige y se cierra esa. Una versión más vieja que la que rige no entra | `*CU34Rechazos*` | PASS ([salida](./evidencia/pruebas.txt)) |
| H1.S1.M2 | Regresión de `tarifas` y barrido | [pruebas.txt](./evidencia/pruebas.txt) | PASS ([salida](./evidencia/pruebas.txt)) |

## A medias
ninguna

## Pendiente
El texto de AP-CU34-08 en el backoffice (`apps/backoffice/src/app/nucleo/errores.ts`), de su dueño.

## Evidencia
[pruebas.txt](./evidencia/pruebas.txt). Sin cambio visual en esta rama.

## No cubierto
- Con el backoffice y en TEST.

## Desvíos del plan
ninguno

## Riesgos residuales y deuda
- Compara con la versión que rige: si ya está incompleta, no lo nota. Eso lo ve el control previo de #1134.

## Decisiones y ambigüedades
ninguna
