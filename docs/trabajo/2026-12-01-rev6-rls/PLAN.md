# Plan — REV-6: revisión ultra estricta de EJEC-6 (RLS con rol real en grupos, organizador, cumplimiento, transparencia)

- Fecha: 2026-12-02 · Repos: PasanakuBackend · Rama revisada: `claude/mvp-ejec6-rls-otros-servicios` @ `842a7b16` vs `origin/dev`
- Resultado observable: la orquestadora recibe `INFORME.md` con veredicto PASS/FAIL/BLOCKED por ítem, reproducido (no copiado del REPORTE).
- Kill-test: correr las pruebas nuevas con los arreglos revertidos; si siguen verdes, no prueban nada.

## Alcance
- IN: solo documentos en `docs/trabajo/2026-12-01-rev6-rls/`. Experimentos (mutaciones, ataques) en el árbol local, revertidos y NO commiteados.
- OUT: corregir código de producto, `plataforma/`, `sql/`.

## H1 — Revisión reproducida
**CA:** Dado el head 842a7b16, cuando se ejecutan los 8 ítems del encargo, entonces cada uno tiene veredicto con comando y salida literal.
**DoD:** `INFORME.md` escrito; salidas en `evidencia/`; push a `claude/mvp-rev6-rls`.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.M1 | Ataques a CU-75/CU-03 (cambiar id) | ataque ejecutado con rol real | `gradlew ... --tests <ataque>` salida | HECHO |
| H1.M2 | Tests nuevos fallan sin el arreglo / con mutación | rojo observado | salida de gradle | HECHO |
| H1.M3 | Caminos OK (≥5) con rol real | tests verdes reproducidos | salida de gradle | HECHO |
| H1.M4 | Control negativo sin contexto | 0 filas reproducido | salida | HECHO |
| H1.M5 | Diff vs alcance | sin plataforma/ ni sql/ | `git diff --name-only` | HECHO |
| H1.M6 | Regresión 4 módulos | 0 fallos | salida gradle | HECHO |
| H1.M7 | Propuesta de base | análisis con riesgos | lectura + chequeo | HECHO |
| H1.M8 | Palabras del reporte vs evidencia | discrepancias listadas | — | HECHO |
| H1.M9 | INFORME + push + aviso | push OK | `git push` | HECHO (ver REPORTE) |

## H2 — Segunda vuelta (8476fa73), pedida por la orquestadora
**CA:** Dado 8476fa73, cuando se re-verifican R6-01..07, se buscan caminos nuevos para bajar la calificación y se corre la regresión, entonces cada hallazgo tiene estado con evidencia.
**DoD:** sección «Segunda vuelta» en INFORME.md; evidencias 10–14; push.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.M1 | R6-01 + ATQ-9..12 | caminos para bajar ejercitados | `--tests *CURev6SegundaTest` | HECHO |
| H2.M2 | Negativas rojas sin arreglo / M1 | rojo observado | 2 corridas gradle | HECHO |
| H2.M3 | Política nativa R6-02 simulada | titular lee solo lo suyo | psql revertido | HECHO |
| H2.M4 | Regresión 4 módulos | 0 fallos | gradle | HECHO |

## H3 — Tercera pasada (81660253)
**CA:** R6-08/R6-09 verificados rojo-antes/verde-después; caminos nuevos de `elevarTipoDe` y concurrencia ejercitados; regresión de cumplimiento.
**DoD:** §Tercera pasada en INFORME.md; evidencias 15–17; push. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.M1 | ATQ-13..15 | ejecutados | `--tests *CURev6TerceraTest` | HECHO |
| H3.M2 | ATQ-11/12 sin arreglo | rojo | gradle | HECHO |
| H3.M3 | Regresión cumplimiento | 0 fallos | gradle | HECHO |
| H3.M4 | Informe + push + aviso | push OK | `git push` | HECHO |

## H4 — Cuarta pasada (e9ccdc69)
**CA:** R6-10/R6-11 reproducidos rojo-antes/verde-después; la carrera CU-02×CU-03 se ejercita de modo que CU-03 escriba; regresión de cumplimiento. **DoD:** §Cuarta pasada; evidencias 18–21; push. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.M1 | ATQ-16 sin/con arreglo | resultados de las 20 carreras | `--tests *CURev6CuartaTest` | HECHO |
| H4.M2 | Pruebas EJEC-6 con 81660253 | rojo | gradle | HECHO |
| H4.M3 | Regresión + privilegios | 0 fallos | gradle, psql | HECHO |
| H4.M4 | Informe + push + aviso | push OK | `git push` | HECHO |

## H5 — Quinta pasada (bea1352d)
**CA:** R6-12 y B-27 reproducidos rojo-antes/verde-después; deriva del esquema; ataques de lectura, mutación y concurrencia; regresión. **DoD:** §Quinta pasada; evidencias 22–25; push. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.M1 | Deriva y aplicación x2 | 0 diff, exit 0 | python + psql | HECHO |
| H5.M2 | ATQ-16/17/18 | ejecutados | gradle | HECHO |
| H5.M3 | Pruebas EJEC-6 sin arreglo | rojo | gradle | HECHO |
| H5.M4 | Regresión cumplimiento | 0 fallos | gradle | HECHO |
| H5.M5 | Informe + push + aviso | push OK | `git push` | HECHO |

## H6 — Sexta pasada (21283921)
**CA:** R6-13/R6-14 rojo-antes/verde-después; carreras adversarias sin pérdidas; regresión. **DoD:** §Sexta pasada; evidencias 26–28; push. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H6.M1 | Carreras y pruebas EJEC-6 | 0 fallas | gradle | HECHO |
| H6.M2 | R6-13 sin arreglo | rojo | gradle | HECHO |
| H6.M3 | Regresión cumplimiento | 0 fallos | gradle | HECHO |
| H6.M4 | Informe + push + aviso | push OK | `git push` | HECHO |
