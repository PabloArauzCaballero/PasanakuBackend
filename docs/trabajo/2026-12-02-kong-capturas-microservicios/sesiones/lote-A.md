# Lote A — Capturas fuera del árbol (H1.S1 y H1.S2)

Rama: `claude/kong-a-capturas` desde `origin/dev`. Rol: `sesiones/EJECUTOR.md`.

## Archivos tuyos (exclusivos)
- Binarios de evidencia versionados: `docs/trabajo/**/evidencia/**`, `evidencia/**` y `apps/web/capturas/**`
  (solo `.png .jpg .jpeg .webp .gif .webm .mp4`). Los `.txt` y `.md` de evidencia **se quedan**.
- `.gitignore`, un script nuevo `scripts/ci/sin_capturas.sh` y su paso en `.github/workflows/` (solo ese
  paso y los pasos `upload-artifact`).
- `.claude/rules/40-reporte-obligatorio.md`, `.claude/rules/95-frontend.md` y `.claude/skills/visual-proof/**`.
- `docs/trabajo/2026-12-02-kong-capturas-microservicios/inventario/binarios.tsv` y `evidencia/H1.*`.

## NO se toca
Goldens (`**/goldens/**`), íconos y assets de las apps (`AppIcon*`, `mipmap-*`, `LaunchImage*`, `web/icons`,
`web/favicon*`, `landing/assets`). Ninguna reescritura de historial (es H1.S3 y la hace el orquestador al final).

## Microtareas
H1.S1.M1 … H1.S1.M6 y H1.S2.M1 … H1.S2.M2 del `PLAN.md`, con sus CA y DoD literales. Notas:
- M1: clasificá **todo** `git ls-files` de binarios; la suma de clases tiene que dar el total.
- M4: el guard tiene allowlist por patrón, no por archivo. Pegá exit 1 con un fixture temporal y exit 0 sin él.
- M6: la evidencia visual pasa a ser un artifact de CI o un adjunto del PR, enlazado desde el REPORTE.
  Las reglas siguen exigiendo **mirar** las capturas (95.7.2): solo cambia dónde viven.
- S2.M1: verificá la versión vigente de `actions/upload-artifact` en su repositorio oficial antes de escribirla.

## Acuerdo con el MVP (posterior al lanzamiento; lo aplica el revisor)
El guard rechaza solo capturas **nuevas respecto de la base del PR** (`git diff --name-only --diff-filter=A <base>...HEAD`), nunca las preexistentes. El PR no mergea hasta la tanda 2 del MVP; después va H1.S1.M7 (rebase + repetir el `git rm`).

## Decisiones del orquestador tras REV-A2 (2026-12-03 05:15 UTC)
- **P-A1 → excepción registrada.** Las 284 PNG de `docs/trabajo/2026-10-11-alta-atlas-sesion-premium/evidencia/` que referencia `matchesGoldenFile` se quedan donde están. El kill-test del PLAN las excluye con un patrón explícito, y el guard las trata como preexistentes. Moverlas a `*/goldens/` exige tocar tests Dart de `apps/movil` que el MVP está cambiando: queda como deuda (DT-A1), para después de la tanda 2.
- **M4 → arreglar la base del guard.** Hay que comparar contra `git merge-base HEAD origin/<base_ref>` del momento de la corrida, no contra el `base.sha` congelado del evento del PR: hoy cuenta como nuevas las 252 capturas que agregó dev.
