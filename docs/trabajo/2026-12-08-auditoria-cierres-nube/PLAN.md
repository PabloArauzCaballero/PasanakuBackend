# Plan — Auditoría de los HECHO que cerraron las sesiones de la nube

- Fecha: 2026-12-08 · Repos afectados: PasanakuBackend (solo lectura + docs) · Predecesor: merges #753–#763, #766, #767, #769
- Resultado observable: Pablo sabe, con evidencia, si las filas que la nube pasó a HECHO son válidas y si `dev` tiene regresiones.
- Kill-test: volver a correr en la Mac una afirmación ejecutable de la nube y que dé otro resultado.

## Alcance
- IN: filas que pasaron a HECHO entre `efe586a58` (dev antes de #753) y `origin/dev`; código tocado por #757 y #760; CI de `dev`.
- OUT: corregir los planes de origen (se corrigen en otra microtarea si la auditoría encuentra filas inválidas).
- Ambigüedades registradas: ninguna.

## H1 — Validez de los cierres y ausencia de regresiones
**CA:** Dado el estado de `origin/dev`, cuando se audita cada fila nueva en HECHO y se re-ejecuta una muestra, entonces cada fila queda clasificada (válida / sin evidencia / falsa) y la regresión está en verde o con el rojo clasificado.
**DoD:** `evidencia/auditoria-filas.txt` + `evidencia/reejecucion-*.txt` + CI de dev.
**Estado:** HECHO

### H1.S1 — Auditoría y re-ejecución
**CA:** Toda fila nueva en HECHO tiene evidencia localizable o queda señalada; la muestra re-ejecutada coincide.
**DoD:** salidas en `evidencia/`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Auditar rutas de evidencia de las 114 filas nuevas en HECHO | cada fila con su veredicto | `python3 auditoria.py` → `evidencia/auditoria-filas.txt` | HECHO — 127 filas nuevas en HECHO: 93 con evidencia en disco, 34 señaladas y revisadas a mano (`evidencia/auditoria-filas.txt`; ver REPORTE) |
| H1.S1.M2 | Re-ejecutar el test de grupos de #757 (alias compartido) | 3 niveles en verde | `./gradlew :servicios:grupos:test --tests '*AliasDeTransferencia*'` | HECHO — 4/0 en integrationTest con Testcontainers (`evidencia/reejecucion-757-alias.txt`) |
| H1.S1.M3 | Re-ejecutar el verificador de estados de #760 | test en verde | `python3 -I scripts/test_verificar_estados_frontend.py` | HECHO — 4 tests OK + verificador OK sobre dev (`evidencia/reejecucion-760-estados-front.txt`) |
| H1.S1.M4 | Re-ejecutar una muestra de afirmaciones de integración de la nube | coinciden con lo declarado | gradle/flutter dirigidos → `evidencia/reejecucion-*.txt` | HECHO — 6 clases, 34 tests, 0 fallos; los conteos coinciden con lo declarado (`evidencia/reejecucion-muestra-nube.txt`) |
| H1.S1.M6 | Cerrar plan-correcciones H1.S4.M2 con la re-ejecución de M2 | fila en HECHO con evidencia | `grep H1.S4.M2 PLAN.md` | HECHO |
| H1.S1.M5 | CI completo de `dev` sobre la punta auditada | todos los jobs en verde | `gh run view <id> --json jobs` | HECHO — run 48082739625 (#765) success: test, webTest, integrationTest, contractTest, sagaTest, cobertura, Flutter 1422, Angular, portal E2E (`evidencia/regresion-765.txt`) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Filas HECHO sin corrida real | Avance inflado | Se bajan a A MEDIAS en su plan de origen |
