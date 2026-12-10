> **AVANCE: 0 / 3 — 0,0 %.**

# Reporte — dec7-movil

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec7-movil-20261210`
- Peldaño de evidencia alcanzado: `DISCOVERED` (solo documentación escrita; ninguna verificación terminada).

## Completado
ninguna

## A medias
### H1.S1.M1 — regresión completa
- Qué anda: `./gradlew verificar` arrancó y llegó a la generación OpenAPI (`evidencia/H8S1M1-verificar-completo.txt`).
- Qué no anda: sin resultado final al cerrar este reporte.
- Qué falta exactamente: leer BUILD SUCCESSFUL/FAILED, pegarlo y, si falla, clasificarlo (regla 80.4).
- Dónde quedó: rama `claude/dec7-movil-20261210`, solo docs.
### H1.S2.M1 — campaña local
- Qué anda: nada nuevo.
- Qué no anda: guiones `h2_*`/`h3_*` anteriores a D25/D28 sin actualizar.
- Qué falta exactamente: levantar el stack (ensayo dec3), actualizar guiones, correr `campania_todo.py`.
- Dónde quedó: sin cambios de código.
### H1.S3.M1 — estados en los planes
- Qué falta: reflejar los resultados anteriores en los seis planes.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| TestFlight H1.S3.M1, H1.S6.M3, H1.S8.M4; Face ID H1.S1.M4 | A MEDIAS/TODO | iPhone de Pablo |
| Recarga H4.S3.M3 | BLOQUEADO | parámetro sin fuente (97.5.4) |
| Recarga H7.S2.M3, H7.S2.M4 | A MEDIAS | emulador/dispositivo; recorrido en TEST |

## Evidencia
`evidencia/H8S1M1-verificar-completo.txt` (parcial).

## No cubierto
Todo lo del plan salvo el arranque de Gradle.

## Desvíos del plan
ninguno

## Riesgos residuales
Sin Flutter SDK ni emulador en el contenedor.

## Decisiones y ambigüedades
ninguna nueva
