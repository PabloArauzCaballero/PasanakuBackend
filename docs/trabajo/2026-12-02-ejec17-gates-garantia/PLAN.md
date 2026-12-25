# Plan — EJEC-17 · Gates `testBarrido` y `spotlessCheck` de garantía en verde

- Fecha: 2026-12-02 · Repos afectados: PasanakuBackend (solo `servicios/garantia/` + este directorio) · Predecesor: EJEC-14 (`claude/mvp-ejec14-descargo-cumplimiento`, REPORTE §Pendiente)
- Rama: `claude/mvp-ejec17-gates-garantia` desde `origin/claude/nice-mayer-29szbv` (`70dc90d7c`)
- Resultado observable: `./gradlew :servicios:garantia:testBarrido :servicios:garantia:spotlessCheck` termina con `BUILD SUCCESSFUL` en la base de integración, y la regresión de garantía (test, webTest, integrationTest) sigue con el mismo número de casos en verde.
- Kill-test: correr ambos gates; si alguno da FAILED, no está hecho. Contar casos de la regresión antes/después: si baja, no está hecho.

## Alcance
- IN: formato (`spotlessApply`) de los archivos de `servicios/garantia` en violación; partir los tests de más de 300 líneas (u otras reglas de `BarridoTest`) sin perder casos ni aserciones.
- OUT: comportamiento de producción; otros servicios; `buildSrc`; `plataforma/`; reglas del barrido (no se aflojan); la rama de EJEC-7b (moneda).
- Ambigüedades registradas:
  - A1: EJEC-14 reportó `CU25RolRealTest.java` 366 líneas como única violación de `testBarrido`; se confirmará con la corrida base. Supuesto: partir por tema en un archivo hermano que reusa la misma fixtura. Confirmar con Pablo / dueño de garantía.
  - A2: `spotlessApply` también reformatea 2 archivos de `src/main` (`CU29DevolverFondo.java`, `FondoRepositorio.java`). Es solo formato (comentarios y una línea en blanco), sin cambio de comportamiento; se acepta como parte del lote porque el gate lo exige.

## H1 — Gates de garantía en verde sin cambiar comportamiento
**CA:** Dado la base de integración, cuando se corren `testBarrido` y `spotlessCheck` de garantía, entonces ambos pasan y la regresión conserva todos sus casos en verde.
**DoD:** salidas antes/después pegadas en `evidencia/`; conteo de casos igual o mayor; `git diff --stat` limitado a `servicios/garantia/`.
**Estado:** HECHO

### H1.S1 — Línea base
**CA:** Dado la rama recién creada, cuando se corren gates y regresión, entonces queda registrado qué falla y cuántos casos pasan.
**DoD:** `evidencia/antes-*.txt`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Base local PostgreSQL 16 en 127.0.0.1:5433 con el esquema (necesaria para `generateJooq`) | `generateJooq` deja de fallar por conexión | `psql -p 5433 -c 'select 1'` + `sql/aplicar.sql` exit 0 | HECHO |
| H1.S1.M2 | Gates antes | salida registrada con los rojos identificados | `./gradlew :servicios:garantia:testBarrido spotlessCheck --continue` → `evidencia/antes-gates.txt` | HECHO |
| H1.S1.M3 | Regresión antes | conteo de casos registrado | `./gradlew :servicios:garantia:test webTest integrationTest --continue` → `evidencia/antes-regresion.txt` | HECHO |

### H1.S2 — Correcciones
**CA:** Dado los rojos de la línea base, cuando se aplican formato y partición, entonces cada gate pasa.
**DoD:** gate correspondiente en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `spotlessApply` en garantía | `spotlessCheck` verde | `./gradlew :servicios:garantia:spotlessCheck` → BUILD SUCCESSFUL | HECHO |
| H1.S2.M2 | Partir tests >300 líneas (y lo que el barrido exija) sin perder casos | `testBarrido` verde; mismos `@Test` | `./gradlew :servicios:garantia:testBarrido` → BUILD SUCCESSFUL; `grep -c @Test` antes = después | HECHO |

### H1.S3 — Regresión después
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Gates + regresión después | ambos gates verdes, casos ≥ antes, todo verde | `./gradlew :servicios:garantia:test webTest integrationTest testBarrido spotlessCheck --continue` → `evidencia/despues-regresion.txt` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Docker Hub 429 para Testcontainers | integrationTest no corre | imagen desde `mirror.gcr.io` re-etiquetada (como EJEC-14) |
| Conflicto con EJEC-7b (moneda) | merge manual | solo formato y estructura de tests; lista de archivos en el REPORTE |
