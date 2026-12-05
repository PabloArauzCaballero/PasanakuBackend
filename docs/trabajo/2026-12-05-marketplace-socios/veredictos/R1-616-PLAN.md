# Plan — Revisión R1 del PR #616 (L1 tienda)

- Fecha: 2026-12-05 · Repo: pasanakubackend · Predecesor: `R0-616.md` (FAIL, head `bd574aec7`)
- Resultado observable: veredicto `R1-616.md` en esta rama y comentario «R1 PASS/FAIL» en #616 con el SHA revisado.
- Kill-test: un hallazgo R0 cuya reproducción original siga pasando (mutante que sobrevive) o CI roja atribuible.

## Alcance
- IN: verificar los 8 hallazgos R0 sobre el head `7d3b16212`; generados vs generador; repetir la revisión del
  encargo original (alcance, contrato, índice, orden/cursor, filtros, BOLA/BFLA, respuesta mínima, importes); mutantes.
- OUT: escribir código de producto o empujar a `claude/mkt-ola1-L1-tienda`; mergear.

## H1 — Veredicto R1
**CA:** dado el head actual, cuando se reproducen los hallazgos R0 y la revisión completa, entonces el veredicto
cita comando + salida por cada punto. **DoD:** `R1-616.md` commiteado y empujado; comentario en #616.

| ID | Microtarea | DoD | Estado |
|---|---|---|---|
| R1.M1 | Alcance contra «archivos L1» sobre (#613 + dev) | `git diff --name-only <ref> HEAD` | HECHO |
| R1.M2 | Generadores sin diff | `generar_ddl/semillas/inyectar_metadata/catalogo_de_datos` + `git status --porcelain` vacío | HECHO |
| R1.M3 | Esquema y semillas x2 en PG16 | `aplicar.sql`, `sembrar*.sql` EXIT=0 | HECHO |
| R1.M4 | EXPLAIN real de la consulta extraída del fuente | plan con `ix_pieza_creativa_busqueda` | HECHO |
| R1.M5 | Suites publicidad test/webTest/integrationTest/testBarrido | gradle EXIT=0 + conteos | HECHO |
| R1.M6 | Verificadores (bóveda, criterios, pruebas_web, seguridad) | EXIT=0 | HECHO |
| R1.M7 | Mutantes R0 (M2–M9) + nuevos | corredor `mutantes.py`, sobrevivientes en suites completas | HECHO (M5b sobrevive → hallazgo 1) |
| R1.M8 | CI del head | `check-runs` sin rojos | HECHO |
| R1.M9 | Veredicto + comentario | push + comentario | HECHO |
