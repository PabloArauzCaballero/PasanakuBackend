# Plan — PRE-PR: adelantar los rojos de los PR nice-mayer → dev y → test

- Fecha: 2026-12-02 · Repos: PasanakuBackend · Rama: `claude/mvp-pre-pr` (desde `origin/claude/nice-mayer-29szbv` @ 8a1a6ba4f)
- Resultado observable: Pablo sabe, antes de abrir los PR a `dev` y `test`, qué conflictos y qué gates de CI van a fallar, y los de lint/longitud ya están corregidos en esta rama.
- Kill-test: un job de ci.yml que la CI corre y este reporte no menciona.

## Alcance
- IN: merge-tree contra dev/test; ejecutar los jobs de ci.yml que el contenedor permita; correcciones mecánicas de lint/partición de archivos.
- OUT: tocar dev/test/main/nice-mayer; abrir/cerrar PR; cambiar comportamiento; debilitar tests.
- Ambigüedades: ninguna registrada al inicio.

## H1 — Diagnóstico PRE-PR
**CA:** Dado nice-mayer, cuando se simula el merge y se corre la CI, entonces cada conflicto y cada fallo queda listado y clasificado.
**DoD:** salidas literales en `evidencia/` + `REPORTE.md`.
**Estado:** HECHO (diagnóstico); 3 fallos abiertos fuera del mandato mecánico, ver REPORTE.md

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | merge-tree vs dev y test | conflictos listados | `git merge-tree --write-tree` | HECHO |
| H1.S2.M1 | yarn lint | resultado literal | `yarn lint` | HECHO |
| H1.S2.M2 | yarn test:front (serie) | resultado literal | `yarn test:front` | HECHO |
| H1.S2.M3 | job boveda (verificar_*.py, ci_pasos) | resultado literal | scripts python | HECHO |
| H1.S2.M4 | job codigo (spotless, check, testBarrido, erroresCatalogo) | resultado literal | `./gradlew ...` | HECHO |
| H1.S2.M5 | job pruebas (test, webTest, integrationTest, contractTest, sagaTest, jacoco) | resultado literal | `./gradlew ...` | HECHO |
| H1.S2.M6 | esquema ×2 (job base) | resultado literal | `psql -f aplicar.sql` ×2 | HECHO |
| H1.S2.M7 | gates Flutter 3.44.8 | resultado literal | format/analyze/test | HECHO |
| H1.S3.M1 | correcciones mecánicas de lint/longitud | lint verde | `yarn lint` | HECHO |
| H1.S4.M1 | REPORTE.md | primera línea PRE-PR | archivo en disco | HECHO |
