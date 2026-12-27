> **AVANCE: 6 / 7 — 85,7 %.**

# Reporte — Unión del tramo 2B

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e15-contabilidad-extracto-20261225-h3` (#1075)
- Peldaño de evidencia alcanzado: TESTED. Falta terminar la integración de ocho servicios sobre la punta final.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Están #1075, #998, #999, #1114, #1152 y los arreglos de pruebas del simulado y de notificaciones | `git merge-base --is-ancestor` | PASS |
| H1.S1.M2 | Compila todo el repositorio | `./gradlew testClasses` | PASS |
| H1.S1.M3 | Actualizar desde dev y desde test da el mismo esquema que una base nueva | `pg_dump -s` | PASS |
| H1.S1.M4 | Los controles de Python del CI | `scripts/verificar_*.py` | PASS |
| H1.S1.M5 | Clientes, ejemplos del simulado y front | `yarn test:front` | PASS, 17 de 17 |
| H1.S1.M6 | Integración de nueve servicios que el tramo 2A no toca | `integrationTest --rerun` | PASS, 2.152 pruebas |

Salidas: `evidencia/union.txt`.

## A medias
### H1.S1.M7 — Integración de los ocho servicios que cambian
- Qué anda: núcleo (984), erp (155), aportes (383), auditoría (122) e inversiones (163) pasaron en `1c4da0f13`, antes de sumar el tramo 2A. Sobre la punta final compilan.
- Qué no anda: nada conocido.
- Qué falta exactamente: terminar sobre `7f2521afc` núcleo, erp, identidad, aportes, auditoría, inversiones, notificaciones y publicidad, y el `check` con cobertura de todo. Están corriendo; el CI de este PR las cubre también.
- Dónde quedó: en esta rama; compila.

## Pendiente
ninguna

## Evidencia
En `evidencia/union.txt`. Artifact de capturas: ninguno, la unión no trae cambios visuales propios.

## No cubierto
- Integración de identidad, notificaciones y publicidad sobre la unión: todavía no terminó.
- Los servicios reales corriendo juntos.
- Android e iOS.

## Desvíos del plan
- La punta se armó dos veces: el tramo 2A se sumó después de probar la primera.

## Riesgos residuales
- Los asientos atrasados quedan con la fecha en que se procesan, no con la del hecho. Si ese mes ya cerró, van al primer mes abierto.

## Decisiones y ambigüedades
- El contrato de identidad queda en 2.20.0: une 2.14.0 y 2.19.0, las dos aditivas.
- `rol-real-tope.json` se recalculó con su guion; ningún tope sube.
