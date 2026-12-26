# Reporte — Tercera tanda hacia `dev`

> **AVANCE: 2 / 5 — 40 %.**

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-tanda-tres-20261226`
- Peldaño: `RUNS` para la unión; cada pieza tiene el suyo en su propio reporte.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Unidos `dbd74474b`, `46db40b52`, `7e35dc6f8` y `9dc592817` | `git log --merges` | Sin conflictos |
| H1.S1.M2 | Generados al día, sin clientes ni ejemplos | `bash scripts/regenerar.sh --rapido` | «Todo al dia: no cambio ningun archivo generado.» |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M3 | TODO | Dos pruebas de 116 y 120, y su revisión |
| H1.S1.M4 | TODO | CI del PR |
| H1.S1.M5 | TODO | Los dos anteriores |

## No cubierto
La app contra los servicios reales juntos, un teléfono real y el servidor de TEST: se miran en el pase del domingo.

## Desvíos del plan
ninguno

## Riesgos residuales
- 216: TEST necesita `CRIBADO_LISTAS_SIMULADAS=true`; sin ella ningún alta de negocio termina.
- 286: no tiene interruptor; se despliega primero el servidor y después la app.

## Decisiones y ambigüedades
La cuota con código queda fuera hasta que la persona dueña decida si se pide siempre.
