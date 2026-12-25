> **AVANCE: 2 / 7 — 28,6 %.**

# Reporte — Corrida 5: cuatro cambios en un solo PR

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h12`, sobre `7f2521afc6`
- Peldaño de evidencia: **WRITTEN**. La unión está hecha; las suites están corriendo y todavía no hay resultado.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Un merge por cada cambio, con un solo conflicto resuelto | `git log --merges` | PASS, [`union.txt`](./evidencia/union.txt) |
| H1.S1.M2 | Regenerado sin deriva | generadores y 8 verificadores | PASS, [`union.txt`](./evidencia/union.txt) |

## A medias
### H1.S1.M3 — Backend entero
- Qué anda: las suites arrancaron sobre la unión.
- Qué no anda: nada conocido; todavía no hay resultado.
- Qué falta exactamente: que terminen los 17 servicios y la plataforma, y corregir lo que falle.
- Dónde quedó: rama subida, sin PR.

### H1.S1.M7 — El diálogo dice qué entrega es
- Qué anda: muestra período y grupo; 14 pruebas de la pantalla en verde.
- Qué no anda: nada conocido.
- Qué falta exactamente: repetir el E2E y mirar la captura; el servidor de prueba no arrancó a tiempo con las suites de Java corriendo.
- Dónde quedó: en la rama; compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4 | TODO | Corre sola cuando termina el backend |
| H1.S1.M5 | TODO | Que E1 cierre la corrida 4 |
| H1.S1.M6 | TODO | El turno de CI de F1 |

## Evidencia
- [`evidencia/union.txt`](./evidencia/union.txt). Capturas: ninguna propia; cada PR trae las suyas.

## No cubierto
- Todo lo de H1.S1.M3 en adelante. El recorrido con los servicios reales juntos y TEST.

## Desvíos del plan
Ninguno.

## Riesgos residuales
- La 183 cambia 422 por 503 ante un error de otro servicio: puede romper una prueba que esperaba el 422.

## Decisiones y ambigüedades
- Lo de E3 entra solo si trae su propio PR y permiso (F1).
