# Reporte — Quién puede cancelar una votación (condición 195)

> **AVANCE: 4 / 9 — 44,4 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h28` · Destino: PRODUCCIÓN
- Peldaño de evidencia alcanzado: H1 `TESTED` · H2 sin empezar.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Quien administra el grupo no puede cancelar una votación ajena: recibe lo mismo que un extraño | `CU63CancelarTest` | PASS |
| H1.S1.M2 | Con un voto puesto no se cancela: 422 `AP-CU63-10` | `CU63CancelarTest` | PASS |
| H1.S1.M3 | Un voto y una cancelación a la vez no se pisan | `CU63CancelarTest`, dos transacciones reales | PASS |
| H1.S1.M4 | grupos 3.12.0 y CU-63 al día | `verificar_criterios.py`, `verificar_boveda.py` | 0 |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M1 a M3 | TODO | Nada; es lo que sigue |
| H2.S2.M1 y M2 | TODO | Lo anterior |

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt): las dos pruebas de simultaneidad fallan sin el candado. Sin cambio visual.

## No cubierto
- La app no ofrece cancelar una votación todavía: no hay pantalla que probar.

## Desvíos del plan
- `AcuerdosListadoWebTest` comprobaba que administrar lo decidiera el servidor; ahora comprueba que administrar no se mira.

## Riesgos residuales
- Hasta que exista el freno de H2, una votación abusiva con votos solo termina por resultado o por vencimiento. Hoy no pasa: disolución y traspaso están apagados.

## Decisiones y ambigüedades
- El voto de quien propuso también cuenta como voto y le impide cancelar. Es la lectura literal de «mientras no tenga votos»; decisión provisoria de la orquestadora, que la confirma con el usuario antes de producción. La app tiene que avisarlo antes de votar (H2.S2.M2).
