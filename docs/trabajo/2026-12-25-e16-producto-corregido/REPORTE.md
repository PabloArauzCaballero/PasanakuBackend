# Reporte — Un producto aprobado que se corrige vuelve a venderse (condición 118 de TEST)

> **AVANCE: 4 / 4 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e16-producto-corregido-20261225`
- Peldaño de evidencia: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Moderación puede revisar lo corregido; la versión revisada queda intacta con su revisión | `integrationTest --tests '*CU147ProductoCorregido*'` | PASS, `evidencia/pruebas.txt` |
| H1.S1.M2 | Dos correcciones seguidas usan la misma pieza; de dos moderadores decide uno; un producto ya trabado se destraba | mismo comando | PASS |
| H1.S1.M3 | Una compra retenida se entrega y se paga durante la revisión; una nueva se rechaza sin reservar | `--tests '*CU139CompraDeProductoCorregido*'` | PASS |
| H1.S1.M4 | El portal bloquea «Reanudar» y dice por qué | `yarn ng test` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
`evidencia/pruebas.txt`. Artifact de capturas: ninguno.

## No cubierto
- El recorrido con los servicios reales y la pantalla en el navegador. El recorrido lo tiene T2.
- El CI, que corre con el PR.

## Desvíos del plan
ninguno

## Riesgos residuales
- Mientras se revisa el cambio, el producto no está a la venta. El negocio lo reanuda después de la aprobación.
- En «Mis compras», quien ya compró ve el título y la imagen nuevos antes de que se aprueben. Ya pasaba antes de este cambio.
- Si el negocio edita una pieza que nadie revisó todavía justo cuando alguien la modera, se puede aprobar un contenido distinto del que se leyó. También es anterior: se corrige haciendo que la revisión diga qué versión leyó.

## Decisiones y ambigüedades
- La orquestadora aceptaba el mínimo o mantener a la venta la versión aprobada. Se eligió el mínimo: sin SQL ni cambio de contrato.
- El arreglo de `editarContenido` es de E3, que lo escribió y lo pasó; acá se sumaron las pruebas y el portal.
