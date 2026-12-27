> **AVANCE: 4 / 4 — 100 %.**

# Reporte — Un grupo iniciado se ve en curso (condición 225)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h21`, sobre dev 9c52b00de
- Peldaño: `REGRESSION_VERIFIED` en `grupos`. La app no la toca este trabajo.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Confirmado con datos: al iniciar un grupo de 3 personas, usuarios activos no subía | `integrationTest --tests '*CU69CicloRolReal*'` antes del arreglo | FAIL esperado: 3, dio 0 (`evidencia/indicadores-antes.txt`) |
| H1.S1.M2 | El detalle trae `iniciado`: falso antes, verdadero después; el estado no cambia | la misma, y `webTest` | PASS (`evidencia/regresion.txt`) |
| H1.S1.M3 | Al iniciar, usuarios activos sube 3 y el volumen 4500,00 (3 cupos × 500,00 × 3 periodos); uno completo sin empezar no cuenta | la misma | PASS |
| H1.S1.M4 | Regresión de `grupos` y `auditoria` | ver evidencia | 0 fallos |

## A medias
ninguna

## Pendiente
ninguna acá. El texto «En curso» de la app es de E2.

## Evidencia
- `evidencia/indicadores-antes.txt`, `evidencia/regresion.txt`. Capturas: ninguna, sin cambio visual.

## No cubierto
- La app contra este servidor y todos los servicios juntos.
- La consulta de los tableros con volumen.

## Desvíos del plan
ninguno

## Riesgos residuales
- Usuarios activos y volumen comprometido van a subir de golpe con el despliegue: es la corrección, no crecimiento. Los períodos ya publicados no se recalculan. Avisado a E16.
- Una app vieja ignora el campo y sigue mostrando el texto de hoy.

## Decisiones y ambigüedades
- Decidido por la orquestadora: se informa un dato nuevo y no se cambia el estado del grupo.
- El backoffice muestra «Conformado» en su listado de grupos; no se tocó.
