> **AVANCE: 9 / 9 — 100 %.**

# Reporte — ajustes de los recordatorios de cuota (CU-81)

- Fecha: 2027-01-02 · Plan: [PLAN.md](./PLAN.md) · Ramas: claude/f1-recordatorios-ajustes-20270101 (PR #1307, en dev) y
  claude/f1-cierre-restricciones-20270102
- Peldaño: REGRESSION_VERIFIED en CI: ea76b35d8a (#1307, en dev) y c58892b6fe (PR #1308).

## Completado
| ID | Qué se logró | Verificación | Resultado |
|---|---|---|---|
| H1.S1.M1–M5 | Aislar por cuota y grupo; métricas y ALR-87; push simulado; todos los escalones; fuera pago en proceso y grupo cancelado | CI del PR #1307 en ea76b35d8a | PASS |
| H1.S2.M1–M3 | La fila mala solo apaga su escalón y se avisa antes; cuota ilegible nombrada; titulares que faltan se notan | `gh pr checks 1308` | PASS |
| H1.S2.M4 | Guía de encendido | archivo en `docs/operacion` | PASS |

El ensayo de ALR-87 con `promtool` corrió en Actions (corrida 53252981593): 7 casos `OK`, los dos nuevos incluidos.

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
Corridas de GitHub Actions de los PR #1307 y #1308, y 53252981593 (flujo temporal, borrado con su rama).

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
