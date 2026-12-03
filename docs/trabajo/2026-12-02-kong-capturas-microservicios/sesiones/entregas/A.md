# Entrega — Lote A (capturas fuera del árbol)

> **AVANCE DEL LOTE: 3 / 8 — 37,5 %.**

- Rama: `claude/kong-a-capturas` (desde `origin/pablo/plataforma/kong-capturas-microservicios`, `f8ed5943f`)
- Rol: `sesiones/EJECUTOR.md` · Alcance: `sesiones/lote-A.md`
- Peldaño del lote: `WRITTEN` (M1 `VERIFIED`: inventario observado y sumado)

| ID | Microtarea | Estado | Comando del DoD | Evidencia |
|---|---|---|---|---|
| H1.S1.M1 | Inventario de binarios clasificados (6400 = 5921 captura + 52 golden + 284 golden-en-evidencia + 49 asset + 79 evidencia-texto + 15 herramienta). Re-ejecutado: la 1.ª versión contaba como captura 284 referencias de `matchesGoldenFile` | HECHO | `python3 inv.py binarios.tsv golden_ev.txt` + `cut -f1 \| uniq -c` vs `git ls-files --eol` (scripts pegados en la evidencia) | `evidencia/H1.S1.M1.txt` |
| H1.S1.M2 | `git rm` de las capturas de evidencia (5921 borradas) | A MEDIAS — anda: 5921 capturas fuera del árbol, 0 goldens/assets tocados, kill-test con `-z` restando goldens-en-evidencia = 0. No anda: el kill-test literal devuelve 284 PNG que son referencias de `matchesGoldenFile` (goldens) en `docs/trabajo/2026-10-11-alta-atlas-sesion-premium/evidencia/`. Falta: P-A1 (`sesiones/pedidos/A.md`) y re-ejecutar el kill-test. Dónde: esta rama, commit del `git rm` | kill-test | `evidencia/H1.S1.M2.txt` |
| H1.S1.M3 | `.gitignore` para evidencia binaria (png/jpg/jpeg/webp/gif/webm/mp4 bajo `**/evidencia/**` + `apps/web/capturas/`) | HECHO | `git check-ignore -v --no-index docs/trabajo/x/evidencia/a.png` → regla `.gitignore:92`; límites (mayúsculas, subdirs, video) e inválidos (.txt/.md, goldens, íconos) | `evidencia/H1.S1.M3.txt` |
| H1.S1.M4 | Guard de CI `scripts/ci/sin_capturas.sh` + paso en `ci.yml` (job `detectar-cambios`) | HECHO (local; el run real de CI se verá en el PR) | 8 casos: exit 0 sin fixture · exit 1 con `evidencia/a.png` · exit 1 con nombre con espacio/mayúsculas/video · exit 0 allowlist · exit 0 existente modificada · exit 2 base inexistente | `evidencia/H1.S1.M4.txt` |
| H1.S1.M5 | Goldens y assets intactos | EN CURSO | `git diff --stat origin/dev -- goldens/íconos` | `evidencia/H1.S1.M5.txt` |
| H1.S1.M6 | Reglas 40, 95.7 y skill `visual-proof` → artifact de CI | TODO | `grep -rn png ...` | `evidencia/H1.S1.M6.txt` |
| H1.S2.M1 | Paso `actions/upload-artifact` | TODO | `gh api .../runs/<id>/artifacts` | `evidencia/H1.S2.M1.txt` |
| H1.S2.M2 | Plantilla del REPORTE enlaza el artifact | TODO | `grep -n artifact .claude/rules/40-reporte-obligatorio.md` | `evidencia/H1.S2.M2.txt` |

## No cubierto

(se completa al cerrar)
