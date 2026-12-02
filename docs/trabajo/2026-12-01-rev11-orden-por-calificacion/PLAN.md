# Plan — REV11 · Revisión ultra estricta de EJEC11 (orden de cobro por calificación)

- Fecha: 2026-12-02 · Repos: PasanakuBackend (solo docs) · Predecesor: EJEC11 `ec2f89be` (base EJEC8 `54cfb980`)
- Resultado observable: la orquestadora recibe `INFORME.md` con veredicto PASS/FAIL/BLOCKED por ítem (1–9), salida
  literal reproducida y hallazgos R11-NN con severidad, archivo:línea, reproducción y corrección.
- Kill-test: un ítem con veredicto sin salida literal reproducida en `evidencia/`.

## Alcance
- IN: lectura de código/diff de `ec2f89be` vs `origin/dev`; ejecución de tests/regresión; pruebas propias en scratchpad
  (no versionadas en el producto); informe en `docs/trabajo/2026-12-01-rev11-orden-por-calificacion/`.
- OUT: corregir código de producto (prohibido por el encargo). No se toca nada fuera de esta carpeta.
- Ambigüedades: ninguna registrada al abrir.

## H1 — Informe de revisión
**CA:** Dado el encargo, cuando la orquestadora lee el INFORME, entonces cada ítem 1–9 tiene veredicto con evidencia.
**DoD:** archivos en disco + push a `claude/mvp-rev11-orden-por-calificacion` + mensaje a la orquestadora.
**Estado:** HECHO (veredicto de la revisión: FAIL, ver INFORME)

### H1.S1 — Reproducción y verificación
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Ítem 1: tests dirigidos con rol real + regresión `--rerun-tasks` | salida pegada | `./gradlew ... --rerun-tasks` → `evidencia/i1-*.txt` | HECHO |
| H1.S1.M2 | Ítem 2: casos borde del orden | salida pegada | prueba ad-hoc → `evidencia/i2-*.txt` | HECHO |
| H1.S1.M3 | Ítem 3: privacidad del puntaje ajeno | veredicto con salida | grep + prueba → `evidencia/i3-*.txt` | HECHO |
| H1.S1.M4 | Ítem 4: servicio a servicio | veredicto con salida | lectura + tests → `evidencia/i4-*.txt` | HECHO |
| H1.S1.M5 | Ítem 5: transparencia caída/lenta | veredicto con salida | prueba → `evidencia/i5-*.txt` | HECHO |
| H1.S1.M6 | Ítem 6: puntaje vigente | veredicto con salida | SQL → `evidencia/i6-*.txt` | HECHO |
| H1.S1.M7 | Ítem 7: A6 y compatibilidad de contrato | veredicto con salida | grep consumidores → `evidencia/i7-*.txt` | HECHO |
| H1.S1.M8 | Ítem 8: `ci_pasos.sh` | «FALLOS: ninguno» o FAIL | `bash ci_pasos.sh` → `evidencia/i8-*.txt` | HECHO |
| H1.S1.M9 | Ítem 9: palabras del reporte vs evidencia | veredicto | lectura cruzada → INFORME | HECHO |
| H1.S1.M12 | Tercera pasada hasta `182ac0df` | veredicto por hallazgo | regresión + propias + ci → `evidencia/r3-*.txt` | HECHO |
| H1.S1.M11 | Re-revisión hasta `c5c62944` | veredicto por hallazgo | regresión + propias + ci en worktree → `evidencia/r2-*.txt` | HECHO |
| H1.S1.M10 | INFORME + REPORTE + push + mensaje | archivos y push | `git push` rc 0 | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Postgres/stack no disponible | ítems BLOCKED | levantar el cluster local; declarar BLOCKED con evidencia |
