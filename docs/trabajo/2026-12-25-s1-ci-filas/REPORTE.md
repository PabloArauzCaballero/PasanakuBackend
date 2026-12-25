# Reporte — S1: filas de CI y de planes que dependían de #960

> **AVANCE: 7 / 7 — 100,0 %.** Las 7 microtareas de S1 están HECHO. En los planes del lote quedan abiertas 4 filas, cada una con su causa: ci-verde H2.S1.M1 y cierre-backoffice H3.S1.M1 (BLOQUEADO hasta que se decida promover #961 a TEST), l8 H3.S1.M9 (A MEDIAS: 6 de 8 capturas en CI) y l7 H4.S1.M5 (BLOQUEADO: no hay E2E real de la ficha).

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/s1-ci-filas-20261225` (desde dev 383b5cdb) · Sesión: S1 del reparto de `2026-12-25-merge-y-relanzamiento` (rama `claude/nice-cerf-mgl6z8`)
- Peldaño de evidencia: `VERIFIED` para las afirmaciones sobre el CI (check-runs, logs y artifacts reales de GitHub). `DISCOVERED` para los diagnósticos de dependabot (causa demostrada; sin arreglo, porque es otro alcance). Sin código cambiado: no aplica `RUNS`/`TESTED`.

## Completado
| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | Check-runs del HEAD de #960, de su merge y del HEAD de dev registrados | `gh api .../commits/<sha>/check-runs` | PASS: c7b05dd0 → 18 success, 2 skipped, 0 failure · `evidencia/960-check-runs.txt` |
| H1.S1.M2 | ci-verde: H1.S4.M1 y H1.S1.M3 HECHO (H1 HECHO); H2.S1.M1 BLOQUEADO — DECISION_REQUIRED; REPORTE.md que faltaba, escrito | `plan_status.py --path …ci-verde…` | PASS: 10/11, REPORTE completo · `evidencia/plan-status.txt` |
| H1.S1.M3 | Causa de los 3 rojos de dependabot a main (#957, #963, #964, #965) | logs de jobs y de main 38e5fe97 | PASS: main ya está roja sin ningún PR (ver abajo) · `evidencia/dependabot-main.txt` |
| H1.S1.M4 | Causa de los rojos de dependabot del espejo PasanakuFrontend (#64, #70, #72, #73) | `gh api .../check-runs/<id>/annotations` | PASS: 12/12 jobs no arrancaron por facturación de la cuenta · `evidencia/dependabot-frontend.txt` |
| H1.S2.M1 | l6 H1.S1.M4 y l5 H1.S5.M1 HECHO con el CI de #960; l8 H3.S1.M9 A MEDIAS; l7 H4.S1.M5 BLOQUEADO con causa precisada | logs de jobs 153849037956, 153843973441 + artifact 17058429652 | PASS · `evidencia/filas-l5-l8.txt` |
| H1.S2.M2 | cierre-backoffice H1.S1.M3/M4 HECHO; `tareas.json` alineado con GitHub; H2.S1.M1→S2, H2.S1.M2–M3→S3; H3.S1.M1 BLOQUEADO | comprobación de merged por PR citado | PASS: 15/15 merged, 0 filas «en revisión» · `evidencia/cierre-backoffice.txt` |
| H1.S2.M3 | Encabezados de dec4-backoffice y dec6-corr-h12 a HECHO | `plan_status.py --path` | PASS: 10/10 y 11/11 · `evidencia/encabezados.txt` |

## A medias
ninguna (dentro de este plan). Las filas abiertas de los planes del lote están en «Pendiente».

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| ci-verde H2.S1.M1 (#961 → test) | BLOQUEADO — DECISION_REQUIRED | Pablo/el usuario decide promover a TEST (entorno compartido) |
| cierre-backoffice H3.S1.M1 | BLOQUEADO — DECISION_REQUIRED | La misma promoción; luego el recorrido de alta y firma con correo/TOTP en TEST |
| l8 H3.S1.M9 | A MEDIAS | Qué anda: 6 PNG del grafo (3 viewports × 2 temas) en el artifact del CI verde, miradas. Qué no anda: las 2 de «móvil ajustado» no están publicadas. Qué falta: agregar esa variante a `apps/backoffice/e2e/visual-l5-visuales-rotos.e2e.ts` o adjuntarlas al PR. Dónde quedó: solo el PLAN/REPORTE de l8 en esta rama; `apps/` está fuera del lote S1 (le cabe a S3) |
| l7 H4.S1.M5 | BLOQUEADO (SIMULACION-65 ya declarada en su plan) | Escribir la spec `.real.ts` de la ficha (lote `apps/`) y correrla contra el stack con Docker |
| cierre-backoffice H2.S1.M1 / H2.S1.M2–M3 | TODO, movidas | S2 (`claude/s2-triple-factor-20261225`) y S3 (`claude/s3-backoffice-visuales-20261225`) |
| main roja (afecta a dependabot) | sin dueño | Decisión de Pablo: promover dev→test→main, o un PR a main que vuelva openapi-generator a 7.14.0 |
| Espejo frontend sin CI | EXTERNAL | Dueño de la cuenta: Billing & plans de PasanakuFrontend |

## Evidencia
- `evidencia/960-check-runs.txt` · `evidencia/filas-l5-l8.txt` · `evidencia/dependabot-main.txt` · `evidencia/dependabot-frontend.txt` · `evidencia/cierre-backoffice.txt` · `evidencia/encabezados.txt` · `evidencia/plan-status.txt`
```text
$ gh api .../commits/38e5fe977073b8e9ee64c5094db101284e618321/check-runs   (HEAD de main, sin PR)
failure  Formato, reglas propias y compilacion
failure  Dependencias, secretos e imagen
failure  Dependencias vulnerables (OSV-Scanner) / osv-scan
e: .../buildSrc/src/main/kotlin/aportaya.openapi.gradle.kts:42:15 None of the following candidates is applicable:
  Argument type mismatch: actual type is 'Provider<uninferred S (of fun <S : Any> map)>', but 'Provider<out Directory>' was expected.
origin/main gradle/libs.versions.toml: openapi-generator  = "7.28.0"
origin/dev  gradle/libs.versions.toml: openapi-generator  = "7.14.0"

$ gh api repos/PabloArauzCaballero/PasanakuFrontend/check-runs/156479266874/annotations
failure: The job was not started because recent account payments have failed or your spending limit needs to be increased.
```
- Artifact de capturas usado: `backoffice-capturas-f47c7577dcbd153fb020c8304b14d4f88166a767` — https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/49915618003/artifacts/17058429652 (miradas: `l5/cierre-flujos-escritorio-light.png`, `-tablet-dark.png`, `-movil-light.png`, `-movil-dark.png`).

## No cubierto
- dev integrado (383b5cdb) no tiene un CI completo: el run push del merge de #960 quedó `cancelled` y el de #894 solo corrió los jobs del impacto. Lo que se afirma de #960 se apoya en el CI del PR.
- De las 6 capturas del grafo miré 4 (escritorio claro, tablet oscuro, móvil claro, móvil oscuro); no inspeccioné tablet claro ni escritorio oscuro.
- Ni main ni el espejo frontend se arreglaron: solo se diagnosticaron.
- No se clonó PasanakuFrontend: todo salió de la API de GitHub.

## Desvíos del plan
- Se tocó `docs/trabajo/2026-12-12-backoffice-aportaya/tareas.json` (otra carpeta): es el artefacto que nombra el DoD de cierre-backoffice H1.S1.M4, y no tiene otro dueño en el reparto. Solo cambió el campo `carril`.
- En dec4-backoffice H1.S4.M1 y dec6-corr-h12 H4.S1.M1 se cambió una palabra («todo fue 200» → «todas las respuestas fueron 200»; «Todo contra el plan» → «Todos los mapeos contra el plan»): `plan_lib._estado_de` leía esa palabra como estado TODO. El sentido no cambia.
- Se escribió el REPORTE.md de ci-verde, que no existía (regla 40).
- Se actualizaron las líneas de AVANCE de los REPORTE de l6, l5, l8, l7, cierre-backoffice, dec4-backoffice y dec6-corr-h12 para que coincidan con sus planes.

## Riesgos residuales
- **Defecto visual encontrado (PRODUCT_BUG, sin arreglar: `apps/` está fuera del lote S1):** a 390 px, en claro y en oscuro (`l5/cierre-flujos-movil-light.png`, `l5/cierre-flujos-movil-dark.png` del artifact 17058429652), el texto `(UsuariosInternosControllerWebTest);` del recuadro «Lo que el código no sostiene todavía» de `/sistemas/flujos` sobrepasa el borde derecho del recuadro: es una palabra larga sin corte. Para la sesión S3 o un carril de `apps/backoffice`: dejar que el texto corte palabras largas y volver a capturar a 390 px.
- `plan_lib._estado_de` (`.claude/hooks/plan_lib.py:56`) toma la primera palabra de estado que encuentre en cualquier parte de la celda, con TODO primero: una nota libre con «todo» marca TODO una fila HECHO. Fuera del lote S1 (hooks); corregirlo exige tocar código de producción del equipo con su `--self-test`.
- El artifact que mandó la orquestadora (run 49421306418, artifact 16827426369) es de un run **cancelado** de otra rama (`codex/backoffice-cierre-20261213`); se usó el del run verde 49915618003.
- Todo PR a main va a seguir fallando los 3 checks mientras main tenga openapi-generator 7.28.0 con el `buildSrc` actual.

## Decisiones y ambigüedades
- Artifact de evidencia: se tomó el del run verde del HEAD de #960 en lugar del indicado (cancelado). Confirmar con la orquestadora.
- Las filas movidas a S2/S3 quedan en TODO con la nota de destino (no HECHO ni DESCARTADO): su estado real vive en los planes de esas ramas.
