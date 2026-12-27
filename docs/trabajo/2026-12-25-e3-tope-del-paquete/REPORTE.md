> **AVANCE: 5 / 5 — 100 %.**

# Reporte — El tope del paquete se explica

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Base: `6732add15` (unión 8+9)
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | 409 con el tope, el máximo y los usados | `integrationTest --tests '*TopeDelPaquete*'` | PASS |
| H1.S1.M2 | «Tu paquete admite hasta 5 productos y ya tenés 5…», con el foco en el aviso | `yarn test` · `test:e2e tope-del-paquete` | PASS: 174 y 6 |
| H1.S1.M3 | El aviso corta el texto largo | `test:e2e tope-del-paquete` | PASS; sin el arreglo falla por 887 px |
| H1.S1.M4 | Se bloquea siempre el negocio antes que su paquete | `integrationTest --tests '*AltasALaVez*'` | PASS; sin el arreglo, falla |
| H1.S1.M5 | Dos envíos iguales a la vez devuelven el mismo producto | la misma prueba | PASS |

## A medias
Ninguna.

## Pendiente
Ninguno.

## Evidencia
```text
publicidad: test, webTest y CU147TopeDelPaqueteTest -> BUILD SUCCESSFUL
portal: Tests 174 passed (174) · tope-del-paquete: 6 passed
sin overflow-wrap, móvil: Expected <= 0, Received 887
```
- Capturas: tres anchos y dos temas, miradas; salen con la suite del portal en CI (`productos-tope`, `productos-titulo-largo`).

## No cubierto
El portal contra servicios reales. En el servidor sí: alta sin lugar, 409 `AP-CU175-05` con sus números.

## Desvíos del plan
Ninguno.

## Riesgos residuales
Ninguno nuevo.

## Decisiones y ambigüedades
El contrato documenta dos respuestas 409; la versión la pone la unión.
