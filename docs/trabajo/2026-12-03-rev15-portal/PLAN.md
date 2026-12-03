# Plan — REV-15 · revisión independiente del portal step-up v2 (EJEC-15)

- Fecha: 2026-12-03 · Repos afectados: ninguno (solo este documento) · Predecesor: EJEC-15 (`claude/mvp-ejec15-portal-stepup-v2`)
- Resultado observable: el equipo lee en `INFORME.md` un veredicto PASS/FAIL con hallazgos citados por ruta y gates corridos por la revisora.
- Kill-test: un hallazgo sin ruta o un gate sin salida pegada.

## Alcance
- IN: diff contra nice-mayer, dobles de entregas vs 2.10.0, P-12 vs garantía 1.3.1, `yarn lint`, `yarn test:front`, `test:a11y`, E2E del portal, `ci_pasos.sh`.
- OUT: modificar la rama revisada o código de producción.
- Ambigüedades: ninguna nueva (P-12 se trata en el informe).

## H1 — Informe de revisión
**CA:** Dado el diff, cuando la revisora corre los gates y compara contratos, entonces el informe da veredicto con hallazgos y evidencia.
**DoD:** salidas en `evidencia/`; `INFORME.md` con veredicto en la primera línea; push sin force.
**Estado:** HECHO

### H1.S1 — Revisión y gates
**CA:** cada punto del encargo tiene conclusión con evidencia. **DoD:** archivos de `evidencia/`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Revisar diff (step-up, UI, estados, a11y, privacidad) | hallazgos con ruta | `INFORME.md` §1 | HECHO |
| H1.S1.M2 | Comparar dobles con entregas 2.10.0 | tabla campo por campo | `INFORME.md` §2 | HECHO |
| H1.S1.M3 | Verificar P-12 contra garantía 1.3.1 | conclusión con ruta | `INFORME.md` §3 | HECHO |
| H1.S1.M4 | Correr gates en serie | salidas pegadas | `evidencia/*.txt` | HECHO |
| H1.S1.M5 | Reproducir M1 | spec temporal en rojo | `evidencia/repro-m1-neto-cacheado.txt` | HECHO |
