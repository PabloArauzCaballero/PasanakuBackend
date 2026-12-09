> **AVANCE: 0 / 2 — 0,0 %.** (provisional, sesión en curso; `A MEDIAS` cuenta como no hecha). De las 15 filas abiertas de `2026-10-08-endurecimiento-integral` ninguna cambió de estado todavía.

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec4-endurecimiento-20261209`
- Peldaño de evidencia: `UNKNOWN` para las filas; solo descubrimiento.

## Completado
ninguna

## A medias
### H1.S1.M1 — stack completo local
- Qué anda: Docker daemon con `sudo dockerd`; pulls por `mirror.gcr.io` y por digest; infra (Postgres, PgBouncer, Redis, Kafka) sana con `despliegue/ensayos/ciclo_central_stack.sh`.
- Qué no anda: `construir_imagenes.sh` (imágenes desde `despliegue/Dockerfile`) falla en este entorno: Gradle dentro del build no confía en la CA del proxy (`PKIX path building failed`) y `apt` usa HTTP plano, que el proxy rechaza. Por eso se usa `ciclo_central_stack.sh` (jar en el host).
- Qué falta exactamente: ver Evidencia.
- Dónde quedó: solo documentación.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H15.S1.M1–M5, H16.S1.M3, H16.S1.M4 | BLOQUEADO (decisión de Pablo, D30/D31) | no se tocan |
| H17.S7.M3 | BLOQUEADO | clave SSH del dueño; ya simulado en 3 niveles en su fila |

## Evidencia
`evidencia/` (vacío por ahora).

## No cubierto
Todo lo no listado en Completado.

## Desvíos del plan
Ninguno.

## Riesgos residuales
Ninguno nuevo.

## Decisiones y ambigüedades
Ninguna. `gradlew.bat` modificado en el árbol `main` del contenedor no es mío: no se tocó (se trabaja en un worktree aparte).
