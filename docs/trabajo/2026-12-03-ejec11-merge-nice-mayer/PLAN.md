# Plan — EJEC-11 relevo f · merge de nice-mayer dentro de `claude/mvp-ejec11-orden-por-calificacion`

- Fecha: 2026-12-03 · Repos: PasanakuBackend · Predecesor: `docs/trabajo/2026-12-01-ejec11-orden-por-calificacion` (6284dff4f) y SYNC (`origin/claude/mvp-sync`, 7 conflictos)
- Resultado observable: la rama ejec11 contiene `origin/claude/nice-mayer-29szbv` (merge `--no-ff`, sin force), con ambos comportamientos vivos, y `git merge-tree` de ejec11 sobre nice-mayer da limpio.
- Kill-test: `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` con conflictos, o un test de CU-69/CU-71/CU-137 en rojo.

## Alcance
- IN: los 7 archivos en conflicto; regeneración de `scripts/metadata_enriquecida.json` con `generar_semillas.py` (→ `inyectar_metadata.py`); un test que pruebe los dos lados de cada archivo de código; regresión grupos+transparencia; `ci_pasos.sh`; `yarn test:front --concurrency=1`; esquema ×2 + deriva.
- OUT: nice-mayer, dev, test, main; PRs; rebase/force; cualquier corrección funcional fuera del merge.
- Ambigüedades: cifra de restricciones en planes/docs → 203 (194 base +1 ejec11 +8 nice-mayer), confirmada por `verificar_boveda.py` («cifras vigentes … 203 restricciones»), no elegida a mano.

## H1 — Merge limpio y ambos comportamientos vivos
**CA:** Dado el merge, cuando se corre la regresión y la CI local, entonces todo en verde y nice-mayer ← ejec11 no tiene conflictos.
**DoD:** salidas pegadas en `evidencia/`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Resolver 5 docs/planes/JSON | 0 marcadores; JSON = salida del generador | `verificar_boveda.py` TODO OK + `generar_semillas.py` sin diff | HECHO |
| H1.S1.M2 | Resolver `CU69IniciarGrupo.java` (R8-01 periodo_abierto + CU-137 orden + EventoDeInicio) | compila | `:servicios:grupos:compileJava` rc 0 | HECHO |
| H1.S1.M3 | Resolver `ReputacionRepositorio.java` (`componentesDe` + `cerrarVigencia`) | compila | `:servicios:transparencia:compileJava` rc 0 | HECHO |
| H1.S2.M1 | Test: inicio emite `grupos.periodo_abierto` Y asigna orden por calificación | test verde | `integrationTest --tests` dirigido | HECHO |
| H1.S2.M2 | Test: tras recálculo CU-71, calificaciones para orden leen el vigente con sus componentes | test verde | `integrationTest --tests` dirigido | HECHO |
| H1.S3.M1 | Regresión grupos + transparencia | 0 fallos | `./gradlew ... integrationTest check` | HECHO |
| H1.S3.M2 | `ci_pasos.sh` 15/15 | FALLOS: ninguno | `bash ci_pasos.sh` | HECHO |
| H1.S3.M3 | `yarn test:front --concurrency=1` | todas las tareas verdes | salida | HECHO |
| H1.S3.M4 | Esquema ×2 sin deriva | rc 0 ×2, DERIVA: ninguna | `aplicar.sql` ×2 + `h10-deriva.py` | HECHO |
| H1.S3.M5 | Merge-tree inverso limpio + push sin force | sin conflictos; push ok | `git merge-tree` + `git push` | HECHO |
| H1.S4.M1 | Segundo merge de nice-mayer (a56851459, avanzó durante la sesión) | 0 conflictos en merge-tree; regresión y ci verdes | `ci_pasos.sh` + regresión gradle + `git merge-tree` | HECHO |
| H1.S4.M2 | Tercer merge de nice-mayer (d467b12a5) | merge-tree limpio; humo 58 selladas | `git merge-tree` + `prueba_humo.sql` + tests transparencia | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Tiempo (tanda 01:00Z) | cierre parcial | push WIP tras cada paso |
