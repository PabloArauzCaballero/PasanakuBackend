# Reporte — Una fecha que no está no se muestra como 1969

> **AVANCE: 5 / 5 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-soporte-20261225-h13`
- Peldaño de evidencia alcanzado: `TESTED`, contra el servidor simulado del contrato.

Donde no hay fecha se ve «—», y el lector de pantalla dice «Sin fecha». Antes salía «31 dic 1969» o «NaN». Además se corrigieron
dos errores con los vencimientos: Facturas de compra y Cobros los mostraban **un día antes**, y una factura que vencía hoy se
marcaba «Vencida» desde las 20:00.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Vacía, nula o ilegible da «—» | `fecha.spec.ts` | PASS |
| H1.S1.M2 | `ap-fecha` lo dice al lector de pantalla y admite otra palabra (`sinFecha`) | `fecha.spec.ts` y las suites de accesibilidad | PASS |
| H1.S1.M3 | Un día sin hora se muestra tal cual | `fecha.spec.ts`, `tablas-de-compras.spec.ts` | PASS |
| H1.S1.M4 | Revisión de los usos | tabla de abajo | hecha |
| H1.S1.M5 | «Vencida» compara con el día de La Paz | `cu103-facturas.spec.ts`: 00:30 y 03:59 UTC no, 04:00 UTC sí | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Usos revisados
| Caso | Dónde | Qué se hizo |
|---|---|---|
| La ausencia significa algo y ya se dice con palabras | bloqueos, incidentes, envíos, plantillas, tarifario, accesos, reversos, desembolsos, expedientes, ficha de grupo | nada: conservan su texto («Sin vencimiento», «Sin reportar»…) |
| El contrato la da por obligatoria | el resto de los listados y fichas | si igual llega vacía, ahora se ve «—» |
| Día sin hora | vencimiento en Facturas de compra y en Cobros | se corría un día; ya no |

Ningún uso necesitó una palabra nueva.

## Evidencia
- E2E completos del backoffice: 663 en verde, uno de ellos al reintento (abajo, en riesgos).
- [`evidencia/suites.txt`](./evidencia/suites.txt).
- Artifact de capturas: Cierres diarios con una fecha vacía y otra normal, en 3 anchos y 2 temas, miradas; consola sin errores.

## No cubierto
- Captura de Facturas de compra: la sesión de prueba no tenía el acceso. El día correcto lo comprueba la prueba de la tabla.
- La app Flutter, que tiene su propio formateador.

## Desvíos del plan
- Se agregó H1.S1.M5 al revisar los usos.

## Riesgos residuales
- `accesibilidad.e2e.ts:15` es inestable: analiza el tablero antes de que termine de pintarse. Pasó al reintento; no se tocó.
- Una fecha obligatoria que llega vacía ahora se ve «—» en vez de un año absurdo: el dato sigue faltando en el origen.

## Decisiones y ambigüedades
- «—» y no «Sin fecha» a la vista, por pedido de la orquestadora.
