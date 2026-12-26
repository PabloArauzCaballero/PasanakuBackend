# Reporte — Los plazos de defensa terminan a la medianoche de La Paz (condición 282)

> **AVANCE: 5 / 5 — 100 %.**

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h31` · Destino: TEST
- Peldaño de evidencia alcanzado: `TESTED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Descargo, apelación y resolución usan `PlazoHabil.limite`, el cálculo común que ya usa `garantia` | `PlazosDeMedidaTest` | PASS; con el cálculo anterior, 6 de 6 fallan |
| H1.S1.M2 | Se apela a las 22:00 y a las 23:59:59 del último día; a las 00:00:00 del siguiente, `AP-CU134-10` | `CU134PlazoEnLaPazTest` | PASS; con el cálculo anterior, 2 de 2 fallan |
| H1.S1.M3 | Sin regresión en `identidad` | `:servicios:identidad:build`, `integrationTest`, `testBarrido` | 1.364 pruebas, 0 fallas |
| H1.S2.M1 | Conteo de solo lectura; sin permiso da error y no 0 | `docs/operacion/plazos-de-medida-contar.sql` | PASS |
| H1.S2.M2 | Corrección en una transacción, con rastro y repetible | `docs/operacion/plazos-de-medida-corregir.sql`, `CU134PlazosGuardadosTest` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- [evidencia/ensayo-guion.txt](./evidencia/ensayo-guion.txt): conteo, corrección, segunda corrida en 0, un rol sin permiso y una apelación confirmada mientras el guion espera la fila. PostgreSQL 16, datos sintéticos, reloj fijado en el ensayo.
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- El guion no se corrió en TEST ni se sabe cuántos plazos hay allí.
- La última fracción de segundo: 23:59:59,5 ya se rechaza. Es la forma del cálculo común y se deja igual que en `garantia`.
- La carrera contra el trabajo diario no se ejercitó: toma la fila con el mismo bloqueo que la apelación.

## Desvíos del plan
- La corrección de los plazos guardados se agregó por decisión de F1.

## Riesgos residuales
- Una medida decidida de noche con el cálculo anterior ya tenía un día de más; se le suman igual las 4 horas, porque nunca se resta.
- Reabrir un plazo vencido no tiene operación en el sistema: el guion solo lo anota y lo lista.

## Decisiones y ambigüedades
- Los vencidos en las últimas 4 horas quedan en la bitácora y en la salida del guion, porque no hay bandeja para expedientes de medida. A confirmar por F1. Entre las 08:00 y las 18:00 de La Paz no puede haber ninguno.
- La app no tiene pantalla de medidas sobre la cuenta: hoy la fecha se ve en el backoffice, siempre en hora de La Paz.
