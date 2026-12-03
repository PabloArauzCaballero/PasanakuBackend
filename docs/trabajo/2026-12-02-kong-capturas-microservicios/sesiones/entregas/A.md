# Entrega — Lote A (capturas fuera del árbol)

> **AVANCE DEL LOTE: 5 / 8 — 62,5 %.**

- Rama: `claude/kong-a-capturas` (desde `origin/pablo/plataforma/kong-capturas-microservicios`, `f8ed5943f`)
- Rol: `sesiones/EJECUTOR.md` · Alcance: `sesiones/lote-A.md`
- Peldaño del lote: `WRITTEN` (M1 `VERIFIED`: inventario observado y sumado)

| ID | Microtarea | Estado | Comando del DoD | Evidencia |
|---|---|---|---|---|
| H1.S1.M1 | Inventario de binarios clasificados sobre la base `f8ed5943f` (6400 = 5883 captura + 38 captura-conservada + 52 golden + 284 golden-en-evidencia + 49 asset + 79 evidencia-texto + 15 herramienta). 3.ª ejecución: las anteriores contaban como captura 284 referencias de `matchesGoldenFile` y 38 diffs de goldens fallidas | HECHO | `python3 inv.py binarios.tsv golden_ev.txt` + `cut -f1 \| uniq -c` vs `git ls-files --eol` (scripts pegados en la evidencia) | `evidencia/H1.S1.M1.txt` |
| H1.S1.M2 | `git rm` de las capturas de evidencia (5883 borradas, = lista `captura` del inventario) | A MEDIAS — anda: 5883 capturas fuera del árbol, 0 goldens/assets/golden-en-evidencia tocados, kill-test con `-z` restando golden-en-evidencia = 0. No anda: el kill-test literal devuelve 284 PNG que son referencias de `matchesGoldenFile` en `docs/trabajo/2026-10-11-alta-atlas-sesion-premium/evidencia/`. Falta: P-A1 (mover esas goldens, fuera del lote) y re-ejecutar el kill-test. Dónde: esta rama; compila (no hay código tocado) | kill-test | `evidencia/H1.S1.M2.txt` |
| H1.S1.M3 | `.gitignore` para evidencia binaria (png/jpg/jpeg/webp/gif/webm/mp4 bajo `**/evidencia/**` + `apps/web/capturas/`) | HECHO | `git check-ignore -v --no-index docs/trabajo/x/evidencia/a.png` → regla `.gitignore:92`; límites (mayúsculas, subdirs, video) e inválidos (.txt/.md, goldens, íconos) | `evidencia/H1.S1.M3.txt` |
| H1.S1.M4 | Guard de CI `scripts/ci/sin_capturas.sh` + paso en `ci.yml` (job `detectar-cambios`) | HECHO (local; el run real de CI se verá en el PR) | 8 casos: exit 0 sin fixture · exit 1 con `evidencia/a.png` · exit 1 con nombre con espacio/mayúsculas/video · exit 0 allowlist · exit 0 existente modificada · exit 2 base inexistente | `evidencia/H1.S1.M4.txt` |
| H1.S1.M5 | Goldens y assets intactos | HECHO | `git diff --cached --stat origin/dev -- '*goldens*' '*AppIcon*' '*mipmap*'` → vacío (y LaunchImage, web/icons, favicon, landing/assets, public, fuentes → vacío); 52/49/284/38 protegidos versionados | `evidencia/H1.S1.M5.txt` |
| H1.S1.M6 | Reglas 40 (§3 y §7), 95.7.1 y skill `visual-proof` (§4.0, antipatrón, DoD) → artifact de CI o adjunto del PR | HECHO | `grep -rn png ...` → solo el ejemplo de Playwright con `dir` ignorado; `grep 'traces, capturas\|→ ruta del archivo'` exit 1. Reglas 10 y 20 fuera del lote: P-A3 | `evidencia/H1.S1.M6.txt` |
| H1.S2.M1 | Paso `actions/upload-artifact@v7` (v7.0.2 verificado en el repo oficial) `f6b` en `ci.yml/frontend`, `if: always()`, sube las capturas de los E2E del backoffice | A MEDIAS — anda: versión verificada, YAML válido, el PR activa el job `frontend`. No anda / falta: el DoD exige un run real con el artifact listado; se completa cuando corra el CI del PR. Dónde: esta rama, `.github/workflows/ci.yml` | `gh api repos/.../actions/runs/<id>/artifacts` → `backoffice-capturas-<sha>` | `evidencia/H1.S2.M1.txt` |
| H1.S2.M2 | Plantilla del REPORTE enlaza el artifact | EN CURSO | `grep -n artifact .claude/rules/40-reporte-obligatorio.md` | `evidencia/H1.S2.M2.txt` |

## No cubierto

(se completa al cerrar)
