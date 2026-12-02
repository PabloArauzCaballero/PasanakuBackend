# Plan — REV-8 aportes: quinta (P-22, B-58, R8-20/21/22) sexta (R8-23..26) y séptima pasada (R8-27/28)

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

## H2 — Sexta pasada: EJEC-8 H10 (`8d185b3cb`), R8-23..R8-26
**CA:** Dado el último commit de EJEC-8, cuando re-corro esquema, regresión, CI y ataques (carrera reembolso‖reversa, reversa‖reversa, mismo mensaje dos veces, rastro de no aplicada, mayor), entonces el INFORME declara el estado de R8-23..26, hallazgos nuevos con archivo:línea y PASS/FAIL en la primera línea.
**DoD:** salidas en `evidencia/sexta-*`; INFORME pusheado sin force.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Esquema ×2 | exit 0 dos veces | `psql -f sql/aplicar.sql` ×2 → `evidencia/sexta-esquema-x2.txt` | HECHO |
| H2.S1.M2 | Regresión aportes | verde o fallo clasificado | `./gradlew --rerun-tasks :servicios:aportes:integrationTest :servicios:aportes:check` → `evidencia/sexta-regresion-aportes.txt` | HECHO (443 verde) |
| H2.S1.M3 | `ci_pasos.sh` | «FALLOS: ninguno» o clasificado | `bash …/ci_pasos.sh` → `evidencia/sexta-ci-pasos.txt` | HECHO (FALLOS: ninguno) |
| H2.S2.M1 | Ataques A1–A4 | resultado por ataque | `./gradlew … --tests '*CURev8SextaPasadaTest'` → `evidencia/sexta-ataques.txt` | HECHO (A3 FAIL = R8-27) |
| H2.S2.M2 | Mayor, bitácora, logs, pacto | sin UPDATE/DELETE, sin PII, pacto idéntico | `git grep`/`psql`/`git diff` → `evidencia/sexta-mayor-y-logs.txt` | HECHO |
| H2.S3.M1 | INFORME + push | veredicto en primera línea | `git push` sin force | HECHO |

## H3 — Séptima pasada: EJEC-8 H11 (`edf298c41`), R8-27/R8-28

**CA:** Dado `edf298c41`, cuando re-corro A1–A4 y los ataques nuevos con dos transacciones reales, entonces cada ataque tiene
resultado y el INFORME abre con el veredicto nuevo. **DoD:** esquema ×2 exit 0, regresión aportes y `ci_pasos.sh` corridos por
mí (o error literal), salidas en `evidencia/septima-*`, push sin force. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Esquema ×2 | exit 0 dos veces | `psql -f sql/aplicar.sql` ×2 → `evidencia/septima-esquema-x2.txt` | HECHO |
| H3.S1.M2 | Regresión aportes | verde o fallo clasificado | `./gradlew --continue --rerun-tasks :servicios:aportes:integrationTest :servicios:aportes:check` → `evidencia/septima-regresion-aportes.txt` | HECHO (449 verde) |
| H3.S1.M3 | `ci_pasos.sh` | «FALLOS: ninguno» o clasificado | `bash …/ci_pasos.sh` → `evidencia/septima-ci-pasos.txt` | HECHO (FALLOS: ninguno) |
| H3.S2.M1 | Ataques A1–A7 | resultado por ataque | `./gradlew … --tests '*CURev8SeptimaPasada*'` → `evidencia/septima-ataques.txt` | HECHO (7/7 PASS) |
| H3.S2.M2 | Mayor, logs, pacto | sin UPDATE/DELETE, sin PII, pacto idéntico | `git grep`/`psql`/`git diff` → `evidencia/septima-mayor-y-logs.txt` | HECHO |
| H3.S3.M1 | INFORME + push | veredicto en primera línea | `git push` sin force | HECHO |
