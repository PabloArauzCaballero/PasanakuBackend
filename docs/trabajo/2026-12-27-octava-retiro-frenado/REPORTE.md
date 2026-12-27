> **AVANCE: 0 / 5 — 0 %.** El recorrido todavía no corrió; la pila se está levantando.

# Reporte — octava: recorrido del retiro de un negocio frenado

- Fecha: 2026-12-27 · [PLAN.md](./PLAN.md) · Rama: local `claude/f1-erp-octava-20261227`, subida a `claude/f1-cierre-erp-20261227`
- Peldaño: `UNKNOWN` para el recorrido.

## Completado
ninguna

## A medias
### H1.S1.M1 — Pila completa arriba
- Qué anda: el guion `despliegue/ensayos/ciclo_central_stack.sh` está lanzado en segundo plano.
- Qué no anda: todavía no hay resultado; no se sabe si los servicios quedan sanos.
- Qué falta exactamente: que termine, revisar su salida y comprobar los servicios.
- Dónde quedó: sin cambios de código.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M2 | TODO | La pila arriba |
| H1.S1.M3 | TODO | El negocio sintético con saldo |
| H1.S1.M4 | TODO | H1.S1.M3 |
| H1.S1.M5 | TODO | El recorrido terminado |

## Evidencia
ninguna todavía

## No cubierto
Todo el recorrido. Lo único ejercitado es el contrato contra un doble (ver PLAN).

## Desvíos del plan
ninguno

## Riesgos residuales
ninguno

## Decisiones y ambigüedades
- **Quien coordina:** pidió rama nueva `claude/f1-erp-octava-20261227`; el permiso de subida es solo a `claude/f1-cierre-erp-20261227`.
