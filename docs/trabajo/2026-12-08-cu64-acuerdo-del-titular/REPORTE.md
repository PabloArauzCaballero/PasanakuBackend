# Reporte — CU-64: un acuerdo de traspaso vale solo contra el titular que se votó

> **AVANCE: 3 / 3 — 100 %.**

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: pablo/grupos/cu64-acuerdo-del-titular
- Peldaño de evidencia alcanzado: TESTED (reproducción en rojo → verde contra PostgreSQL 16 real; regresión de `grupos` en verde)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Reproducción determinista del doble traspaso (sin carrera) | `:servicios:grupos:integrationTest --tests '*CU64AcuerdoDelTitularTest*'` | rojo antes del fix — `evidencia/H1.S1.M1-rojo.txt` |
| H1.S1.M2 | Bajo el bloqueo, el acuerdo se rechaza si el cupo se traspasó después de abrirse su votación | mismo + `*CU64TraspasoConcurrenteTest*` | 1/0 y 9/0 — `evidencia/H1.S1.M2-verde.txt` |
| H1.S1.M3 | Regresión de `grupos` | `:servicios:grupos:test webTest integrationTest` | 145/0 · 189/0 · 385/0 — `evidencia/H1.S1.M3-regresion.txt` |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
`evidencia/H1.S1.M1-rojo.txt`, `evidencia/H1.S1.M2-verde.txt`, `evidencia/H1.S1.M3-regresion.txt`. Base: postgres:16 descartable en 5433 con `sql/aplicar.sql` (igual que CI), bajada al terminar.

## No cubierto
La prueba de carrera sigue siendo probabilística (`@RepeatedTest`); la secuencial cubre el orden que la hacía fallar. No se corrió en TEST.

## Desvíos del plan
El CI pidió dos cosas que no estaban en el plan: el criterio gherkin en `docs/CasosDeUso/CU-64 Traspasar un cupo.md` (la prueba nueva no tenía criterio en la bóveda) y el formato de spotless. El formato llevó `CU64TraspasarCupo` a 302 líneas; la condición pasó a `traspasadoDesdeQueSeVoto(dsl, cupo, Optional<acuerdo>)` y quedó en 300. Re-corrida completa en `evidencia/H1.S1.M3-regresion.txt`.

## Riesgos residuales
La condición usa `traspaso_cupo.fecha` (reloj de la app) contra `acuerdo.abierto_en` (reloj de la base): un desfase de reloj mayor que el tiempo entre abrir la votación y traspasar podría no detectarse. Deuda: guardar el saliente votado en `acuerdo` (cambio de esquema, fuera de alcance).

## Decisiones y ambigüedades
El voto de ADMISION_REEMPLAZO es sobre el titular del momento (así lo dicen los comentarios del caso de uso); no se agregó código de error nuevo: se reutiliza AP-CU64-01 (CUPO_NO_TRASPASABLE) como esperaba la prueba existente.

## Seguridad (regla 90.6)
Amenaza: usar un voto viejo para quitarle el cupo (y su derecho de cobro) a quien lo recibió después. Control: `TraspasoRepositorio.traspasadoDesdeQueSeVoto` consultado bajo `FOR UPDATE` del cupo en `CU64TraspasarCupo`. Test: `CU64AcuerdoDelTitularTest`. Resultado: verde. Residual: el desfase de reloj de arriba.
