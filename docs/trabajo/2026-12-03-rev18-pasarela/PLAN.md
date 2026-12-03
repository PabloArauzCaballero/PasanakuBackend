# Plan — REV-18 · Revisión independiente de EJEC-18 (pasarela simulada)

- Fecha: 2026-12-03 · Repos: PasanakuBackend · Predecesor: EJEC-18 (`origin/claude/mvp-ejec18-pasarela-simulada` @ `5c6bf52c4`) contra `origin/claude/nice-mayer-29szbv`
- Rama: `claude/mvp-rev18-pasarela` (desde la rama revisada; la revisada NO se toca)
- Resultado observable: `INFORME.md` con veredicto y hallazgos R18-nn, cada uno con evidencia ejecutada por la revisora.
- Kill-test: una afirmación del informe sin comando/salida propia en `evidencia/`.

## Alcance
- IN: lectura del diff; pruebas de ataque propias (solo en `src/test` de esta rama de revisión); regresión pedida.
- OUT: corregir código de producto; tocar la rama revisada, dev/test/main/nice-mayer; PRs.
- Ambigüedades: «solo en TEST» vs `@Profile({"local","test"})`: TEST corre con `PERFIL_SPRING=local` (`despliegue/TEST.md:89`), así que `local` ES el perfil de TEST. Supuesto: correcto; confirmar con Pablo.

## H1 — Revisión
**CA:** Dado el diff, cuando se ejercitan perfil, camino real, idempotencia, autorización, PII y front, entonces cada hallazgo tiene severidad y evidencia. **DoD:** INFORME.md con primera línea VEREDICTO. **Estado:** EN CURSO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Arranque real con perfil `production` (modo real y simulada) | sin rutas `/qr/simulador/**` | `gradlew :servicios:aportes:test --tests '*Rev18*'` | TODO |
| H1.S1.M2 | Tests dirigidos de EJEC-18 (caso de uso + web + perfil) | verdes | `gradlew :servicios:aportes:test/webTest --tests ...` | TODO |
| H1.S1.M3 | Ataque: doble clic concurrente, doble webhook, mayor, PII en logs | sin duplicado, sin PII | tests Rev18 | TODO |
| H1.S1.M4 | Front: `yarn lint` y `yarn test:front` | exit 0 | salida | TODO |
| H1.S1.M5 | Regresión aportes `--rerun-tasks`, `testBarrido`, `ci_pasos.sh` 15/15 | verdes | salida | TODO |
| H1.S1.M6 | INFORME.md + push | primera línea VEREDICTO | `head -1` | TODO |
