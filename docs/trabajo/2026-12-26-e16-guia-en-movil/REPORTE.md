# Reporte — La guía de procedimientos entra en el celular con cualquier fuente

> **AVANCE: 1 / 1 — 100 %.**

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e16-guia-en-movil-20261226`
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Las rutas largas se cortan y la página no se estira | `npx playwright test visual-guia` | PASS, 8/0 |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
causa:   /contabilidad/operaciones/{clase}/{operacionId} no se cortaba y fijaba el ancho mínimo de la columna
antes:   sin Inter, 390 px: 8 px de más (igual que la CI) · con letra de ancho fijo: 63 px a 390 y 133 px a 320
después: 0 px en los dos anchos · recorrido 8/0 · unitarias de ayuda 41/0 · typecheck 0 · lint 0
```
- Capturas: miradas en celular, tablet y escritorio; las publica la CI.

## No cubierto
- La corrida en el runner de la CI. Se reprodujo acá cambiando la fuente.
- La suite completa del portal: se corrieron las pruebas de la guía.

## Desvíos del plan
ninguno

## Riesgos residuales
ninguno conocido

## Decisiones y ambigüedades
- La aserción que falló no se tocó. Se sumó un caso sin Inter a 390 y 320 px.
