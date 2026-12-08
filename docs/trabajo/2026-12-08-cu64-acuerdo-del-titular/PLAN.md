# Plan — CU-64: un acuerdo de traspaso vale solo contra el titular que se votó

- Fecha: 2026-12-08 · Repos afectados: PasanakuBackend (servicios/grupos) · Predecesor: ninguno
- Resultado observable: un cupo ya traspasado con un acuerdo no se puede volver a traspasar con OTRO acuerdo votado antes de ese traspaso; el pedido recibe AP-CU64-01 y el titular nuevo conserva el cupo.
- Kill-test: traspasar con el acuerdo de X, después con el de Y sin titular que comprobar (CU-66) → si Y queda con el cupo, no está hecho.

## Hallazgo (PRODUCT_BUG)
CI de #785 (run 48106029448): `CU64TraspasoConcurrenteTest.sinTitularQueComprobar` → `["TRASPASADO","TRASPASADO"]`.
Causa: si el segundo pedido lee el cupo después del commit del primero, toma al titular nuevo como saliente; el acuerdo
del segundo (votado contra el titular anterior) sigue `APROBADO` y sin chequeo de titular (CU-66) nada lo frena.
El bloqueo (`bloquearCupo`) es correcto; falta atar el acuerdo al titular votado. El acuerdo no guarda el saliente,
así que se usa: «no hubo otro traspaso del cupo desde que se abrió la votación» (sin cambio de esquema).

## Alcance
- IN: `TraspasoRepositorio`, `CU64TraspasarCupo` (sección bajo bloqueo), `CU64TraspasoConcurrenteTest`.
- OUT: guardar el saliente en `acuerdo` (cambio de esquema; anotado como deuda).
- Ambigüedades: ninguna; el voto es «reemplazar al titular de ese momento» (comentarios del propio caso de uso).

## H1 — Acuerdo atado al titular votado
**CA:** Dado un cupo traspasado a X con el acuerdo A, cuando se pide traspasarlo a Y con el acuerdo B abierto antes de ese traspaso, entonces AP-CU64-01 y X conserva el cupo.
**DoD:** prueba secuencial nueva en verde + `CU64*` en verde.
**Estado:** HECHO

### H1.S1 — Reproducción y corrección
**CA:** igual al hito. **DoD:** comandos abajo. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Prueba secuencial que reproduce el doble traspaso sin carrera | en rojo antes de la corrección | `./gradlew :servicios:grupos:integrationTest --tests '*CU64TraspasoConcurrenteTest*'` → falla la nueva | HECHO |
| H1.S1.M2 | Bajo el bloqueo, rechazar si hubo otro traspaso del cupo desde que se abrió la votación | la nueva y las 5 de carrera en verde | mismo comando → 0 fallos | HECHO |
| H1.S1.M3 | Regresión de `grupos` | sin fallos nuevos | `./gradlew :servicios:grupos:test :servicios:grupos:integrationTest` | HECHO |
