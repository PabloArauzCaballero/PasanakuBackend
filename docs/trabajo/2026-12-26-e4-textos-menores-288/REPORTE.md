# Reporte — Lo menor de la prueba por pantalla (condición 288)

> **AVANCE: 5 / 6 — 83,3 %.**

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h23` (PRODUCCIÓN, sin CI)
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El lector de pantalla dice a quién se acepta o rechaza | `solicitudes_del_grupo_test.dart` | PASS |
| H1.S1.M2 | La compatibilidad se muestra en palabras | la misma | PASS |
| H1.S1.M3 | Antes de empezar, el grupo dice cuándo se abren las cuotas | `aportar_obligacion_test.dart` | PASS |
| H1.S1.M4 | El alta ya no pide guardar un borrador que siempre se rechazaba | `estado_alta_test.dart` | PASS |
| H1.S1.M5 | Se avisa la pausa de las salidas de dinero | `cambiar_clave_test.dart` | PASS |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M6 | TODO | `DetalleEnlaceDelGrupo` no dice si quien mira ya pidió: hace falta un campo de `grupos` (E11). Hoy, al volver a pedir, `AP-CU68-06` ya lo explica |

## Evidencia
Ver [`evidencia/pruebas.txt`](./evidencia/pruebas.txt). Sin capturas todavía: no hay artifact.

## No cubierto
- Ninguno de estos cambios se miró en capturas ni con un lector de pantalla real.
- El recorrido con servicios reales, después de TEST.

## Desvíos del plan
ninguno

## Riesgos residuales
- Una prueba vieja usaba un puntaje de 720, que el servidor nunca manda: se cambió por 0.50, y 720 quedó como caso inválido.

## Decisiones y ambigüedades
- Un valor fuera de 0 a 1 no se muestra: no se sabe qué significa.
