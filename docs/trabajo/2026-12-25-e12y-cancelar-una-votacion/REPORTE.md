# Reporte — Quién puede cancelar una votación (condición 195)

> **AVANCE: 9 / 9 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h28` · Destino: PRODUCCIÓN
- Peldaño de evidencia alcanzado: H1 y H2 `TESTED`. H2 se hizo en la rama `claude/f1-cierre-dinero-20261227`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Quien administra el grupo no puede cancelar una votación ajena: recibe lo mismo que un extraño | `CU63CancelarTest` | PASS |
| H1.S1.M2 | Con un voto puesto no se cancela: 422 `AP-CU63-10` | `CU63CancelarTest` | PASS |
| H1.S1.M3 | Un voto y una cancelación a la vez no se pisan | `CU63CancelarTest`, dos transacciones reales | PASS |
| H1.S1.M4 | grupos 3.18.0 y CU-63 al día | `verificar_criterios.py`, `verificar_boveda.py` | 0 |
| H2.S1.M1 | Solo quien tiene `VOTACION_FRENAR` (Soporte y Riesgos) busca y detiene | `FrenarVotacionWebTest`; semilla dos veces | PASS |
| H2.S1.M2 | Queda el motivo, quién y cuándo; nadie lo edita ni lo lee desde el grupo | `CU63FrenarTest` | PASS |
| H2.S1.M3 | Un aviso por integrante, sin nombres ni motivo | `AvisoDeVotacionFrenadaRepositorioTest` | PASS |
| H2.S2.M1 | «Soporte → Votaciones» en el backoffice | `pantalla-de-votaciones.spec.ts`, `votaciones.e2e.ts` | PASS |
| H2.S2.M2 | La app avisa a quien la pidió, antes de confirmar su voto | `pantalla_traspaso_test.dart` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt): las dos pruebas de simultaneidad fallan sin el candado. H1 sin cambio visual. H2: [las de la rama de cierre](../2026-12-27-cierre-dinero/evidencia/m1-m5-votacion-frenada.txt).

## No cubierto
- La app no ofrece cancelar una votación todavía: no hay pantalla que probar.

## Desvíos del plan
- `AcuerdosListadoWebTest` comprobaba que administrar lo decidiera el servidor; ahora comprueba que administrar no se mira.

## Riesgos residuales
- Disolución y traspaso siguen apagados: votar y detener se ven recién cuando se enciendan.

## Decisiones y ambigüedades
- El voto de quien propuso también cuenta como voto y le impide cancelar. Es la lectura literal de «mientras no tenga votos»; decisión provisoria de la orquestadora, que la confirma con el usuario antes de producción. La app tiene que avisarlo antes de votar (H2.S2.M2).
