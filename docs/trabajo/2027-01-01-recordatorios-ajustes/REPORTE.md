> **AVANCE: 6 / 9 — 66,7 %.**

# Reporte — ajustes de los recordatorios de cuota (CU-81)

- Fecha: 2027-01-02 · Plan: [PLAN.md](./PLAN.md) · Ramas: claude/f1-recordatorios-ajustes-20270101 (PR #1307, en dev) y
  claude/f1-cierre-restricciones-20270102
- Peldaño: lo del #1307, REGRESSION_VERIFIED (CI verde en ea76b35d8a, fusionado). Los detalles de la revisión, WRITTEN
  hasta que termine la CI de la rama de cierre.

## Completado
| ID | Qué se logró | Verificación | Resultado |
|---|---|---|---|
| H1.S1.M1–M5 | Aislar por cuota y grupo; métricas y ALR-87; push simulado; todos los escalones; fuera pago en proceso y grupo cancelado | CI del PR #1307 en ea76b35d8a | PASS |
| H1.S2.M4 | Guía de encendido | archivo en `docs/operacion` | PASS |

El ensayo de ALR-87 con `promtool` corrió en Actions (corrida 53252981593): 7 casos `OK`, los dos nuevos incluidos.

## A medias
### H1.S2.M1–M3
- Qué anda: código y pruebas escritos; la consulta de la alarma pasa el ensayo.
- Qué no anda: sin veredicto todavía de las pruebas Java.
- Qué falta exactamente: CI verde de la rama de cierre.
- Dónde quedó: claude/f1-cierre-restricciones-20270102.

## Pendiente
ninguna

## Evidencia
Corridas de GitHub Actions del PR #1307 y 53252981593.

## No cubierto
Una página entera inválida de aportes (sigue cortando la vuelta). La alarma evaluada por el vigía real, sin `promtool`.

## Desvíos del plan
Se tocó `despliegue/alertas/reglas.yml` y su ensayo. Cambió una aserción de `GruposYAportesParaAvisosPorHttpTest`: una
fila mala se cuenta en vez de rechazar la página.

## Riesgos residuales
Umbrales provisorios: 26 horas, y «la mitad o más de las cuotas sin titular» (menos que eso no suena; queda la medida
`sin_titular`). La alarma por fila mala depende de que el servicio siga informando: tras un reinicio vuelve en la primera
vuelta. Una cuota excluida por pago en proceso pierde el escalón de ese día.

## Decisiones y ambigüedades
Un grupo con una fila propia mala no cae en la general de ese tramo. Nada escribe hoy el estado CANCELADO de un grupo. Un
grupo disuelto antes de tiempo se sigue recordando: lo decide el dueño.
