# Reporte — pantalla de partidas a aclarar (CU-29)

> **AVANCE: 3 / 7 — 42,9 %.**

- Fecha: 2026-12-31 · Plan: [PLAN.md](./PLAN.md) · Rama: claude/f1-partidas-a-aclarar-pantalla-20261230

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Lectura con cualquiera de las dos firmas | `:servicios:garantia:webTest` | 130 pruebas, 0 fallas |
| H1.S1.M2 | `propuestaPorMi` en el servidor | `:servicios:garantia:integrationTest` | 433 pruebas, 0 fallas |
| H1.S2.M1 | Pantalla, diálogo, ruta y menú | `ng test` completo | 3104 pruebas, 0 fallas (antes de los cambios de la revisión) |

## A medias
### Cambios pedidos en la revisión de fe1bac6f62
- Qué anda: comentario de `@PermisoAlternativo` subido; `puedeDescartar` en el diálogo con prueba vista en rojo; doble clic al autorizar.
- Qué no anda: nada visto en rojo.
- Qué falta exactamente: `bash scripts/regenerar.sh --rapido` (Postman), specs/typecheck/lint tras el arreglo, commit final sin `[skip ci]`.
- Dónde quedó: esta rama.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M3 | TODO | segunda corrida de `regenerar.sh` sin cambios |

## Evidencia
e2e de la pantalla 36/36 antes del ajuste de ancho del identificador; capturas miradas.

## No cubierto
e2e tras el ajuste de ancho (lo corre la CI).
