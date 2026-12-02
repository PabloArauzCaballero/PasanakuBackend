# Plan — REV-8 quinta pasada: aportes (P-22, B-58) y reconciliación (R8-20/21/22)

- Fecha: 2026-12-02 · Repos afectados: ninguno de producción (solo `docs/` en `claude/mvp-rev8-apertura-periodo`) · Predecesor: `docs/trabajo/2026-12-01-rev8-apertura-periodo/` (cuarta pasada)
- Resultado observable: un INFORME con veredicto en la primera línea sobre `origin/claude/mvp-ejec8-apertura-periodo` @ `28b13bad`.
- Kill-test: si la regresión de aportes o `ci_pasos.sh` no se corrió en esta sesión, el veredicto no vale.

## Alcance
- IN: R8-20, R8-21, R8-22, B-58 (contrato vs consumidor de EJEC-12), P-22 (CU14RevertirAporte + consumidor + repositorio).
- OUT: código de producción y la rama de EJEC-8 (no se tocan). Resto del merge de EJEC-5.

## H1 — Revisión independiente
**CA:** Dado el último commit de EJEC-8, cuando se revisa y se corre la regresión, entonces el INFORME clasifica cada hallazgo con archivo:línea y da PASS/FAIL.
**DoD:** salidas en `evidencia/`; INFORME pusheado sin force.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Esquema aplicado ×2 | exit 0 dos veces | `psql -f sql/aplicar.sql` ×2 → `evidencia/esquema-x2.txt` | HECHO |
| H1.S1.M2 | Regresión aportes+grupos | suite en verde o fallo clasificado | `./gradlew … integrationTest check` → `evidencia/regresion-aportes-grupos.txt` | HECHO (433 + 686 verde) |
| H1.S1.M3 | `ci_pasos.sh` | «FALLOS: ninguno» o fallo clasificado | `bash …/ci_pasos.sh` → `evidencia/ci-pasos.txt` | HECHO (FALLOS: ninguno) |
| H1.S2.M1 | Ataques P-22 (lectura + SQL) | hallazgos con archivo:línea | `evidencia/r8-23-*.txt`, `mayor-append-only.txt`, `cu14-dirigidos.txt` | HECHO |
| H1.S2.M2 | Contrato B-58 vs EJEC-12 | compatibilidad decidida | `git show` de ambos pactos y lector | HECHO |
| H1.S3.M1 | INFORME + push | veredicto en primera línea | `git push` sin force | HECHO |
