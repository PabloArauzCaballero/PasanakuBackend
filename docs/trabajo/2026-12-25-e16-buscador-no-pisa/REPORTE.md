# Reporte — El buscador no cancela el clic en una fila (condición 176)

> **AVANCE: 4 / 4 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e16-buscador-no-pisa-20261225`, desde `dev` `b5a47bbe8`
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Escribir y tocar una fila enseguida abre la ficha, aunque tarde en bajar | `yarn ng test` en `packages/ui` | PASS; sin el arreglo, falla. [pruebas.txt](./evidencia/pruebas.txt) |
| H1.S1.M2 | Si la salida no ocurre, la búsqueda se aplica igual | mismo comando | PASS |
| H1.S1.M3 | Al volver atrás, la búsqueda está aplicada, una sola vez | mismo comando | PASS |
| H1.S1.M4 | El catálogo de datos lo cumple con datos de prueba, en pruebas unitarias y en el navegador | `yarn test:front` y `tableros-por-rol.e2e.ts` completo | PASS, tres corridas de 17 |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Evidencia
[pruebas.txt](./evidencia/pruebas.txt). Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- Las otras pantallas que usan la barra no tienen prueba propia: el arreglo está en el componente que comparten.
- El E2E usa respuestas simuladas.
- La prueba original del catálogo pasó en mi corrida sin el arreglo, junto con la nueva, que falló. No reproduje su falla de R6 por separado.
- Si se sale con «atrás» del navegador con algo a medio escribir, ese texto se pierde.

## Desvíos del plan
Ninguno.

## Riesgos residuales
- El texto pendiente queda en el historial de esa pestaña, igual que hoy queda en la dirección cuando la búsqueda se aplica.
- Un clic en los pocos milisegundos en que la búsqueda ya aplicada todavía navega la cancela: la ficha abre, y ese texto se pierde.

## Decisiones y ambigüedades
- «Al volver» es volver atrás en el navegador. Con un enlace a la lista se abre limpia, como hoy pasa con los filtros. A confirmar con la orquestadora.
