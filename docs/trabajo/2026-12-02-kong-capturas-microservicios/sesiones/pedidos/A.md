# Pedidos del lote A a archivos ajenos

## P-A1 — Mover las 284 referencias golden que viven en `evidencia/` (bloquea el kill-test literal de H1)

- **Qué encontré**: 36 tests de `apps/movil` comparan con `matchesGoldenFile` contra PNG versionados en
  `docs/trabajo/2026-10-11-alta-atlas-sesion-premium/evidencia/` (raíz, `h10-visual/`, `h10-texto-200/`,
  `h8-break-ui/`). Ejemplo: `apps/movil/test/goldens/h10_ingreso_visual_test.dart:12-20`,
  `apps/movil/test/identidad/motivo_de_salida_en_ingreso_test.dart:41-44`.
  CI los corre: `ci.yml` job `app-goldens` (`yarn workspace @aportaya/movil test:goldens`) y `test:front`
  (incluye `test/identidad`). Lista resuelta y script en `evidencia/H1.S1.M1.txt`.
- **Por qué no lo hice**: son goldens (el lote A no toca goldens) y los `.dart` están fuera del lote A.
  Borrarlos rompe esos tests (prohibido debilitar tests).
- **Qué hace falta**: que el dueño de `apps/movil/test/**` (carril móvil / MVP) mueva esos 284 PNG a
  `apps/movil/test/goldens/imagenes/evidencia-h8-h10/` (o similar bajo `*/goldens/*`) y actualice las
  constantes `_evidencia`/rutas de los tests, verificando `test:goldens` y `test:front` en el job Linux.
  Después, H1.S1.M2 se re-ejecuta y el kill-test literal da vacío.
- **Mientras tanto**: el guard de CI (H1.S1.M4) solo rechaza capturas **nuevas**, así que estas 284 no lo
  hacen fallar. `.gitignore` (H1.S1.M3) no afecta archivos ya versionados.
- **Decisión que necesita** (no la tomo yo): ¿se mueven a `goldens/` o se acepta una excepción en el
  kill-test para `2026-10-11-alta-atlas-sesion-premium/evidencia`? A confirmar con Pablo / orquestador.

## P-A2 — 38 capturas con `goldens` en la ruta (decisión)

- **Qué encontré**: 38 PNG de evidencia que son diffs de goldens fallidas o capturas de goldens, no
  referencias de test: `docs/trabajo/2026-10-08-endurecimiento-integral/evidencia/carril-L/goldens-fallidos-antes/**`
  (36), `docs/trabajo/2026-10-29-rediseno-bancario-al-repo-desplegado/evidencia/goldens-billetera-portada.png` y
  `docs/trabajo/2026-10-29-rediseno-bancario-tanda-3/evidencia/perfil-goldens.png`. Lista en
  `inventario/binarios.tsv` (clase `captura-conservada`).
- **Por qué no las borré**: el kill-test del PLAN y el DoD de H1.S1.M5 (`git diff --stat origin/dev -- '*goldens*'`)
  protegen todo lo que tenga `goldens` en la ruta, y el lote dice "goldens no se tocan". Ante la duda, se conservan.
- **Decisión que necesita**: Pablo / orquestador — ¿se borran (1,7 MB) en H1.S1.M7 o quedan? Si se borran, el
  DoD de M5 tiene que acotar el pathspec a `'*/goldens/*'`.

## P-A3 — Reglas 10 y 20 todavía nombran capturas en `evidencia/`

- `.claude/rules/10-ciclo-de-trabajo.md:23` (fase 6, artefacto `evidencia/`) y
  `.claude/rules/20-plan-obligatorio.md:14` (`evidencia/ ← salidas, capturas, traces`).
- Fuera del lote A (solo tengo 40, 95 y `visual-proof`). Propuesta: "capturas → artifact de CI o adjunto
  del PR, enlazado desde el REPORTE (regla 40)". Lo aplica el orquestador.
