# Plan — REV-7 sexta pasada (EJEC-7b tanda 7b + 7c: P-27 y R7-27)

- Fecha: 2026-12-02 · Repos: PasanakuBackend (solo lectura de código; escritura solo en `docs/trabajo/2026-12-02-rev7-moneda/` de `claude/mvp-rev7-moneda`)
- Resultado observable: veredicto PASS/FAIL con hallazgos clasificados y reproducidos sobre `581ca50b`.
- Kill-test: un total que sume BOB+USD, una liquidación duplicada del mismo (mes, moneda), o un paso de CI en rojo.

## Alcance
- IN: diff `16450ae1..581ca50b` (tarifas P-27, CU-14 R7-27, inversiones R7-23/CU-128/SALDO_INVERTIDO, garantía R7-20/21, organizador R7-19, cumplimiento R7-24, sql/).
- OUT: modificar la rama de EJEC-7 o código de producción. Mis pruebas adversariales viven solo como evidencia.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| R6.M1 | Esquema 16450ae1→581ca50b ×2 con filas legadas | exit 0 ×2, índices/exclusión presentes | `psql -f sql/aplicar.sql` ×2 → `evidencia/S6-esquema.txt` | HECHO |
| R6.M2 | Regresión núcleo, tarifas, inversiones, garantía, organizador `--rerun-tasks` | 0 fallas | `./gradlew … --rerun-tasks` → `evidencia/S6-regresion.txt` | HECHO |
| R6.M3 | `ci_pasos.sh` | FALLOS: ninguno | `bash ci_pasos.sh` → `evidencia/S6-ci-pasos.txt` | HECHO |
| R6.M4 | Ataques P-27: carrera mismo (mes, moneda), carrera BOB‖USD, cargo en otra moneda que su devengo | salida literal | `CU35Rev7SextaTest` → `evidencia/S6-ataques-p27.txt` | HECHO |
| R6.M5 | Barrido estático: float, importe sin moneda, UPDATE sobre mayor, literales BOB | hallazgos con archivo:línea | grep → INFORME | HECHO |
| R6.M6 | INFORME con veredicto en la 1.ª línea, push sin force | push exit 0 | `git push -u origin claude/mvp-rev7-moneda` | HECHO |
