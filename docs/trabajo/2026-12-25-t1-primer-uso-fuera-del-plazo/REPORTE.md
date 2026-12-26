> **AVANCE: 4 / 4 — 100,0 %.**

# Reporte — Ninguna prueba unitaria paga el primer uso de una herramienta dentro de sus 5 s

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h22`
- Peldaño de evidencia: `VERIFIED` en local. Falta el CI.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Causa demostrada: con la CPU al 40 % de un núcleo cae la misma prueba que en CI, `ajenos()`, a los 6,6 s; ya caliente tarda menos de 1 | `evidencia/tiempos.txt` | ROJO reproducido |
| H1.S1.M2 | Spring se arranca una vez, y falla una vez, al abrir la sesión de JUnit | ídem | 2,6 s al 40 % y 4,0 s al 25 % |
| H1.S1.M3 | Lo mismo con jOOQ, los dobles y el cliente HTTP, para los 17 servicios | ídem | las otras tres clases, en verde |
| H1.S1.M4 | Una prueba por calentamiento: registrado y usando de verdad lo que dice | `*AlAbrirLaSesionTest` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
`evidencia/tiempos.txt`. `test`, `webTest` y `contractTest` de todo el repositorio: `BUILD SUCCESSFUL`.
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- No se reprodujo dentro del CI: la limitación de CPU es local.
- Al 15 % de un núcleo todavía caen dos. El arreglo da margen (entre 1,5 y 6 veces, según la prueba); no lo hace imposible.

## Desvíos del plan
ninguno

## Riesgos residuales
- Cada JVM de pruebas paga ese primer uso aunque no lo necesite.

## Decisiones y ambigüedades
- Ningún plazo, reintento ni prueba existente cambió. Se siguió el patrón que ya había para Mockito.
