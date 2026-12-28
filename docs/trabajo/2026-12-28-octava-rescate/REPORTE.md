# Reporte — Octava: rescate de código sin unir

> **AVANCE: 1 / 4 — 25 %.** (H1.S1.M2 descartada: la lleva otra sesión.)

- Fecha: 2026-12-28 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-recorridos-20261227`
- Peldaño: TESTED en lo traído. Se detuvo por orden de parar recibida de la sesión coordinadora.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `edd70ada14` adaptado | suites de `garantia` y `aportes` | PASS ([salida](evidencia/bloque-1.txt)) |

## A medias
### H1.S1.M3 — Cuando un servicio no contesta
- Qué anda: `65c846dcda` aplicado; `grupos` test/integrationTest/webTest/contractTest/testBarrido en verde (00:58 UTC). Sin el
  cambio de `PrecondicionesDePostulacion`, `CU69EnlaceDeGrupoTest` falla.
- Qué no anda: nada observado.
- Qué falta: `cb34e7f5a3`, `2dc2e23293` (renumerar: AP-CU18-18 y -19 ocupados).
- Dónde quedó: en la rama; compila.

## Pendiente
| ID | Estado | Qué falta |
|---|---|---|
| H1.S1.M4 | TODO | 46efe45ab4, 2e294af43e, b9cf401a18, 49d2a8dde1, 58ee09fcfe, fcad761831 |
| H1.S1.M5 | TODO | 7eaded9d15, bfa6ea46ba, 7265a57998, cb2906999d, 2cda59d2e0, 04f173c01c, 7557d5ce25 |

## Evidencia
[evidencia/bloque-1.txt](evidencia/bloque-1.txt); el bloque 3 solo lo descrito arriba. Sin cambio visual.

## No cubierto
CI. La suite de los demás servicios.

## Desvíos del plan
`76de9aed43` no se trajo: lo lleva quien tiene CU-134.

## Riesgos residuales
Ninguno observado en lo traído.

## Decisiones y ambigüedades
No se abrió PR: falta que lo pida el dueño directamente.
