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
**CA:** Dado el diff, cuando se ejercitan perfil, camino real, idempotencia, autorización, PII y front, entonces cada hallazgo tiene severidad y evidencia. **DoD:** INFORME.md con primera línea VEREDICTO. **Estado:** HECHO (INFORME.md)

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Arranque real con perfil `production` (modo real y simulada) | sin rutas `/qr/simulador/**` | `gradlew :servicios:aportes:test --tests '*Rev18*'` | HECHO (`evidencia/M3-ataques-resumen.txt` Arranque 3/3) |
| H1.S1.M2 | Tests dirigidos de EJEC-18 (caso de uso + web + perfil) | verdes | `gradlew :servicios:aportes:test/webTest --tests ...` | HECHO (`evidencia/M1-M3-resumen-tests.txt`, integrationTest 235/235) |
| H1.S1.M3 | Ataque: doble clic concurrente, doble webhook, mayor, PII en logs | sin duplicado, sin PII | tests Rev18 | HECHO (`evidencia/M3-ataques-resumen.txt` 3/3; R18-02, R18-03) |
| H1.S1.M4 | Front: `yarn lint` y `yarn test:front` | exit 0 | salida | HECHO (`evidencia/M4-*.txt`) |
| H1.S1.M5 | Regresión aportes `--rerun-tasks`, `testBarrido`, `ci_pasos.sh` 15/15 | verdes | salida | HECHO (`evidencia/M5-*.txt`) |
| H1.S1.M6 | INFORME.md + push | primera línea VEREDICTO | `head -1` | HECHO (INFORME.md) |

## H2 — Segunda pasada (EJEC-18c @ `a8853ec4b`, cierre de R18-01)
**CA:** Dado `a8853ec4b`, cuando se ejercita el backoffice sin simulador (404) y con simulador (200), el backend fuera de TEST y la regresión pedida, entonces cada afirmación del INFORME tiene salida propia. **DoD:** INFORME.md con la segunda pasada arriba y primera línea VEREDICTO. **Estado:** HECHO
Ejecución en un worktree desacoplado de `a8853ec4b` (`/home/user/rev18b`); la rama revisada no se modifica (sin commits ni push ahí). Los tests propios de la revisora se copian allí solo para correrlos.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Diff 5c6bf52c4..a8853ec4b: alcance (solo backoffice) y fuente de verdad del entorno | sin flag paralelo; backend sin cambios | `git diff --stat` | HECHO (`git diff` vacío en servicios/contratos/sql) |
| H2.S1.M2 | Backend fuera de TEST: rutas 404 y arranque production/staging rechazado | 404 / no arranca | `gradlew :servicios:aportes:webTest --tests '*Produccion*'` + `integrationTest --tests '*Rev18*'` | HECHO (`P2-regresion-aportes.full.txt`: webTest 130, integrationTest 241) |
| H2.S1.M3 | Specs del front (enlace, ruta, pantalla) + ataques propios del front | verdes; ataques documentados | `yarn workspace backoffice vitest run ...` | HECHO (test:front backoffice 1474/1474; `P2-ataques-sonda-e2e.txt` 2/2 → R18-06, R18-07) |
| H2.S1.M4 | Prueba visual 360/768/1280 × claro/oscuro, capturas MIRADAS | sin defectos visibles | Playwright `visual-pagos-simulados` | HECHO (`P2-visual-e2e.txt` 30/30, capturas miradas) |
| H2.S1.M5 | TEST de punta a punta contra backend real (aportes perfil local + backoffice) | enlace aparece; acredita una vez | sonda HTTP + spec/IT | HECHO parcial-declarado (`P2-sonda-real.txt` 3/3 contra proceso real sin gateway; acreditado por integrationTest; stack completo «No cubierto») |
| H2.S1.M6 | `yarn lint`, `yarn test:front` | exit 0 | salida | HECHO (`P2-yarn-lint.txt` 10/10, `P2-yarn-test-front.full.txt` 14/14) |
| H2.S1.M7 | Regresión aportes `--rerun-tasks`; `ci_pasos.sh` 15/15 | verdes | salida | HECHO (`P2-regresion-aportes.full.txt` EXIT=0; `P2-ci-pasos.txt` 15/15) |
| H2.S1.M8 | INFORME.md (segunda pasada arriba) + REPORTE + push | primera línea VEREDICTO | `head -1` | HECHO (`head -1 INFORME.md`) |
