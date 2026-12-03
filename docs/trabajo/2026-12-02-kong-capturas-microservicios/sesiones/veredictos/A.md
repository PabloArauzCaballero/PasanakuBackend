# Veredicto — Lote A (capturas fuera del árbol) · PR #571

> **VEREDICTO DEL LOTE: FAIL** — 6 PASS · 2 FAIL (H1.S1.M4, H1.S1.M2) sobre 8 microtareas.

- Revisor: REV-A2 (relevo; sesión de nube independiente, no escribió el código) · Fecha: 2026-12-03
- Rama revisada: `claude/kong-a-capturas` @ `22eb9c5c8` · base del lote `f8ed5943f` · PR base.sha `da44e755c` · `origin/dev` `74849bee9`
- Evidencia literal: [`evidencia/REV-A2.txt`](../../evidencia/REV-A2.txt) (solo texto, fixtures sintéticos, sin PII)

| ID | Veredicto | Comando | Salida (recortada) | Motivo |
|---|---|---|---|---|
| H1.S1.M1 | PASS | `uniq -c` de clases en `binarios.tsv` + universo propio (`diff --numstat` binario ∪ ext. imagen/video sobre `f8ed5943f`) y `comm` | 6400 = 49+5883+38+79+52+284+15; universo propio 6376, solo-propio=0, solo-inventario=24 (.txt/.log con CR mezclado, `-text` para `--eol`) | Cada binario cae en una clase; ninguno queda sin clasificar |
| H1.S1.M2 | FAIL (coincide con el `A MEDIAS` declarado) | kill-test literal del PLAN | `284 docs/trabajo/2026-10-11-alta-atlas-sesion-premium/evidencia/` | DoD "kill-test → vacío" no se cumple. Lo borrado es exacto (5883 = clase captura, 0 protegidos borrados, 517/517 protegidos presentes) y las 284 son referencias reales de `matchesGoldenFile` (sus tests pasan): depende de P-A1, decisión de negocio/dueño. La entrega lo declara honestamente; no es sobre-afirmación |
| H1.S1.M3 | PASS | `git check-ignore -v --no-index` sobre 6 rutas | `a.png`→`.gitignore:92`, `B.JPG`→`:93`, `v.webm`→`:97`, `apps/web/capturas/a.png`→`:99`; `.txt` y `goldens/x.png` no ignorados | Captura nueva en `evidencia/` queda ignorada; texto y goldens no |
| H1.S1.M4 | **FAIL** | guard local (8 casos) + log del job 143970807742 del run 47023527011 + reproducción con merge local de `origin/dev` | Local: 0/1/1/0/0/0/1/2 como se espera. **CI real del head actual: `failure`**, `BASE_SHA: da44e755c…` → "el cambio agrega 252 captura(s)"; las 252 son 252/252 capturas que `dev` agregó después de `da44e755c`; el PR agrega 0. Local: base desfasada → exit 1 (252); `origin/dev` → exit 0 | `PRODUCT_BUG` del guard: `github.event.pull_request.base.sha` queda desfasado y `actions/checkout` evalúa el merge commit contra el tip actual de `dev`, así que lo que el MVP sube a `dev` cuenta como "nuevo". El CA ("pasa con capturas preexistentes") se viola en CI real, y como el paso vive en `detectar-cambios`, todo el CI queda skipped. Arreglo sugerido: base = `HEAD^1` cuando HEAD es el merge de GitHub (o `git merge-base origin/${{ github.base_ref }} HEAD`), y `--no-renames` para no depender de `diff.renameLimit` (warning observado) |
| H1.S1.M5 | PASS | `git diff --stat origin/dev...HEAD -- '*goldens*' '*AppIcon*' '*mipmap*' '*LaunchImage*' '*web/icons*' '*favicon*' landing/assets` (y contra `f8ed5943f`) | vacío / vacío. Goldens Flutter locales: `diseno_flutter` **+20 All tests passed!**, `apps/movil` **+274 All tests passed!** | Goldens e íconos intactos y en verde, incluidas las 284 conservadas (cubre el `App — goldens (Linux)` que quedó skipped en CI) |
| H1.S1.M6 | PASS | `grep -rn -i png .claude/rules/40* .claude/rules/95* .claude/skills/visual-proof` + grep de la instrucción vieja | solo `SKILL.md:14` (frase) y `:63` (ejemplo con `dir` ignorado, §4.0); instrucción vieja → exit 1; 95.7.2 "mirar" sigue | No queda ninguna instrucción de versionar capturas |
| H1.S2.M1 | PASS | `gh api …/actions/runs/47018181669/artifacts` | `backoffice-capturas-769fe69d…  76834710  false`; paso `f6b` success | El artifact existe tras un run real. Nota: el run del head actual (47023527011) no llegó a `frontend` por el FAIL de M4; entre ambos heads solo cambian 2 `.md/.txt` |
| H1.S2.M2 | PASS | `grep -n -i artifact .claude/rules/40-reporte-obligatorio.md` | `95:- Artifact de capturas: <nombre> — <URL del run de CI o del adjunto del PR>` | Campo de enlace dentro de la plantilla, sección Evidencia |

## Chequeos de rechazo automático

| Chequeo | Resultado |
|---|---|
| Archivos fuera del lote (`git diff --name-status f8ed5943f HEAD`) | Ninguno: reglas 40/95, skill `visual-proof`, `ci.yml` (solo guard + upload-artifact), `.gitignore`, `scripts/ci/sin_capturas.sh`, `evidencia/H1.*`, `inventario/`, `sesiones/entregas|pedidos/A.md` |
| Binarios de captura agregados (vs `origin/dev` y vs `f8ed5943f`) | 0 |
| Tests borrados / skip / aserción debilitada | Ningún archivo de test no-binario tocado; ningún binario borrado bajo `*/test/` |
| PII / secretos en lo agregado | Ninguno (solo falsos positivos `@2x.png`) |
| API de terceros con doc de versión | `actions/upload-artifact@v7` con nota de verificación de v7.0.2 en `ci.yml` |
| Palabra más fuerte que la evidencia | La entrega dice "guard HECHO … success en el run 47018181669": cierto para ese head, pero el run del head actual lo contradice (ver M4) |

## No cubierto

- No pude bajar el contenido del artifact (blob de Azure bloqueado por el proxy): solo se listó.
- El arreglo del guard no se probó en CI (no es del revisor escribirlo).
- `test:front` de la app no se corrió en local (lo cubrió el job `Frontend` en verde del run 47018181669).
- H1.S1.M7 (rebase tras la tanda 2) y H1.S3 fuera de esta revisión.

## Para pasar a PASS

1. Corregir la base del guard (M4) y obtener un run de CI verde **sobre el head nuevo** con `dev` adelantado respecto de `base.sha`; agregar ese caso a la evidencia.
2. M2: resolver P-A1 (mover las 284 a `*/goldens/` o aceptar la excepción en el kill-test, registrada en el PLAN).
