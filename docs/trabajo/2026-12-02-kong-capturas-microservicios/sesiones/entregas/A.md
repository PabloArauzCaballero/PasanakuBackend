# Entrega — Lote A (capturas fuera del árbol)

> **AVANCE DEL LOTE: 8 / 8 — 100 %.** (ronda 2: H1.S1.M2 con la excepción P-A1; H1.S1.M4 con base por merge-base y CI verde en el run 47042278268)

- Rama: `claude/kong-a-capturas` (desde `origin/pablo/plataforma/kong-capturas-microservicios`, `f8ed5943f`)
- Rol: `sesiones/EJECUTOR.md` · Alcance: `sesiones/lote-A.md`
- PR: https://github.com/PabloArauzCaballero/PasanakuBackend/pull/571 (draft) · CI run 47018181669: success · **ronda 2: run [47042278268](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/47042278268) success** (head `46eaf5515`).
- Peldaño del lote: `WRITTEN` (el más bajo de sus áreas: reglas y plantilla, documentación sin superficie ejecutable). Guard (M4) `VERIFIED` en CI real con dev adelantado; artifact (H1.S2.M1) observado en CI real (también en el run 47042278268: `backoffice-capturas-726fa080…`); inventario, `git rm` + kill-test, `.gitignore` y goldens `TESTED` con salida pegada; reglas y plantilla `WRITTEN` (documentación, verificada por grep)

| ID | Microtarea | Estado | Comando del DoD | Evidencia |
|---|---|---|---|---|
| H1.S1.M1 | Inventario de binarios clasificados sobre la base `f8ed5943f` (6400 = 5883 captura + 38 captura-conservada + 52 golden + 284 golden-en-evidencia + 49 asset + 79 evidencia-texto + 15 herramienta). 3.ª ejecución: las anteriores contaban como captura 284 referencias de `matchesGoldenFile` y 38 diffs de goldens fallidas | HECHO | `python3 inv.py binarios.tsv golden_ev.txt` + `cut -f1 \| uniq -c` vs `git ls-files --eol` (scripts pegados en la evidencia) | `evidencia/H1.S1.M1.txt` |
| H1.S1.M2 | `git rm` de las capturas de evidencia (5883 borradas, = lista `captura` del inventario); excepción P-A1 aplicada (decisión del orquestador 5287f2773): las 284 golden-en-evidencia de `2026-10-11-alta-atlas-sesion-premium/evidencia/` se quedan, deuda DT-A1 | HECHO | kill-test literal del PLAN con la exclusión P-A1 → 0 líneas; la ruta excluida = exactamente las 284 `golden-en-evidencia` del inventario (`cmp` IGUALES) | `evidencia/H1.S1.M2.txt` (ronda 2) |
| H1.S1.M3 | `.gitignore` para evidencia binaria (png/jpg/jpeg/webp/gif/webm/mp4 bajo `**/evidencia/**` + `apps/web/capturas/`) | HECHO | `git check-ignore -v --no-index docs/trabajo/x/evidencia/a.png` → regla `.gitignore:92`; límites (mayúsculas, subdirs, video) e inválidos (.txt/.md, goldens, íconos) | `evidencia/H1.S1.M3.txt` |
| H1.S1.M4 | Guard de CI `scripts/ci/sin_capturas.sh` + paso en `ci.yml` (job `detectar-cambios`). Ronda 2: base = `git merge-base HEAD origin/<base_ref>` calculado en la corrida (`BASE_REF=github.base_ref`; push: `BEFORE_SHA`), ya no `pull_request.base.sha`; `--no-renames` | HECHO | 13 casos locales (los 8 de REV-A2 + rename a goldens, dev adelantado, dev adelantado + captura del PR, push en ceros/real), merge simulado sobre el repo real (exit 0; con la base congelada eran 264) y **run 47042278268 de CI `success`** sobre el head `46eaf5515` con `base.sha` congelado en `da44e755c` y dev en `74849bee9`: paso `Sin capturas nuevas en el repo` success | `evidencia/H1.S1.M4.txt` (ronda 2, §1–12) |
| H1.S1.M5 | Goldens y assets intactos | HECHO | `git diff --cached --stat origin/dev -- '*goldens*' '*AppIcon*' '*mipmap*'` → vacío (y LaunchImage, web/icons, favicon, landing/assets, public, fuentes → vacío); 52/49/284/38 protegidos versionados | `evidencia/H1.S1.M5.txt` |
| H1.S1.M6 | Reglas 40 (§3 y §7), 95.7.1 y skill `visual-proof` (§4.0, antipatrón, DoD) → artifact de CI o adjunto del PR | HECHO | `grep -rn png ...` → solo el ejemplo de Playwright con `dir` ignorado; `grep 'traces, capturas\|→ ruta del archivo'` exit 1. Reglas 10 y 20 fuera del lote: P-A3 | `evidencia/H1.S1.M6.txt` |
| H1.S2.M1 | Paso `actions/upload-artifact@v7` (v7.0.2 verificado en el repo oficial) `f6b` en `ci.yml/frontend`, `if: always()`, sube las capturas de los E2E del backoffice | HECHO | run 47018181669 del PR #571 (success): `gh api .../runs/47018181669/artifacts` → `backoffice-capturas-769fe69d…` (76,8 MB) | `evidencia/H1.S2.M1.txt` |
| H1.S2.M2 | La plantilla del REPORTE (regla 40 §4, sección Evidencia) tiene el campo "Artifact de capturas: nombre — URL" | HECHO | `grep -n artifact .claude/rules/40-reporte-obligatorio.md` → línea 95 dentro de la plantilla | `evidencia/H1.S2.M2.txt` |

## No cubierto

- Ronda 2: después del run 47042278268 solo se pushearon `.md`/`.txt` de este trabajo (evidencia y entrega); el run que dispare ese push no se esperó.
- Ronda 2: el guard en evento `push` (rama `dev`/`main`) y `workflow_dispatch` se probó solo en local (casos 10a/10b y default `origin/dev`), no en CI real.

- El guard corrió en CI solo en su caso verde (el PR no agrega capturas); el rojo se probó local con fixtures.
- **`App — goldens (Linux)` quedó skipped** en el CI del PR (mobile=false): `test:goldens` no se ejercitó contra las 284
  golden-en-evidencia conservadas. `test:front` (incluye `test/identidad`) corrió en verde.
- **Los tests de Flutter no se corrieron** (no hay SDK de Flutter en la sesión de nube). La protección de las 284
  goldens-en-evidencia se basa en un resolver estático de `matchesGoldenFile` (script en `evidencia/H1.S1.M1.txt`),
  que sobre-incluye a propósito. Si el resolver omitió alguna referencia, `test:goldens`/`test:front` del CI del PR
  lo va a mostrar (archivo golden inexistente).
- **Referencias rotas en Markdown**: los `REPORTE.md`/`PLAN.md` históricos que enlazaban PNG borrados quedan con
  enlaces muertos (no se reescriben documentos de trabajos cerrados). La imagen sigue en el historial hasta H1.S3.
- `apps/movil/test/capturas/**` y `packages/diseno_flutter/test/capturas/**` (generadores manuales, fuera de CI)
  comparan contra PNG borrados: sin `--update-goldens` fallan; con él los regeneran (ahora ignorados por `.gitignore`).
- H1.S1.M7 (rebase tras la tanda 2 del MVP) no es de este turno.

## Desvíos del plan

- El universo de "binarios" de H1.S1.M1 es `git ls-files --eol` i/-text ∪ extensión de imagen/video (6400), no el
  6024 del PLAN (dev siguió sumando capturas). Dos clases nuevas: `golden-en-evidencia` (284) y `captura-conservada` (38).
- H1.S1.M2 borra 5883 y no 6205: ver pedidos P-A1 (resuelta: excepción, DT-A1) y P-A2.
- H1.S1.M4 ronda 2: el caso «rename de preexistente a otra `evidencia/`» pasa de exit 0 a exit 1 por `--no-renames` (sugerido por REV-A2): mover una captura a una ruta nueva fuera de la allowlist cuenta como agregarla; moverla a `*/goldens/` (DT-A1) da 0 (caso 6b).
- H1.S1.M5 se mide con `--cached` contra `origin/dev` y contra el merge-base (el DoD literal da lo mismo: vacío).
- H1.S2.M1 usa `@v7` en el paso nuevo; los `@v4` existentes no se tocan (upgrade no pedido).

## Deuda técnica

- **DT-A1** (registrada por decisión del orquestador tras REV-A2, `sesiones/lote-A.md`, commit `5287f2773`): las 284 PNG
  de `docs/trabajo/2026-10-11-alta-atlas-sesion-premium/evidencia/` son goldens de `matchesGoldenFile` (tests Dart de
  `apps/movil`) y quedan en una carpeta de evidencia. Excepción P-A1: el kill-test del PLAN las excluye por ruta y el
  guard las trata como preexistentes. Pago: moverlas a `*/goldens/` y actualizar las rutas de esos tests (dueño:
  `apps/movil/test`, hoy en cambios del MVP), **después de la tanda 2**; entonces se quita la exclusión del kill-test.
  Un `git mv` a `*/goldens/` pasa el guard (caso 6b de `evidencia/H1.S1.M4.txt`). Impacto mientras tanto: 284 binarios
  de evidencia siguen en el árbol y en el historial.

## Decisiones y ambigüedades (a confirmar con Pablo / orquestador)

- P-A1: **resuelta** por el orquestador (5287f2773): excepción en el kill-test; mover las goldens queda como DT-A1.
- P-A2: ¿borrar las 38 `captura-conservada` en H1.S1.M7?
- P-A3: reglas 10 y 20 todavía nombran capturas en `evidencia/` (fuera del lote).
- `apps/web/capturas/` pasa a ignorado: el catálogo web ya se publicaba como artifact `catalogo-capturas`.
