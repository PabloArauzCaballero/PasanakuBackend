# Reporte — L4-fix · Íconos 3D al «Contrato de assets» (H1.S1.M4)

> **AVANCE: 7 / 8 — 87,5 %. CI de #614 sigue en ROJO por `scripts/ci/sin_capturas.sh` (56 `.png/.webp` fuera de su allowlist): es política del guard, fuera de la lista L4; decide Pablo. `flutter test` completo: 231 verdes y 16 rojos PREEXISTENTES en `test/capturas` (los mismos 16 en `origin/dev`); las suites que corre la CI, 231/231 verde.**

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mkt-iconos-3d` (PR #614, sin merge)
- Contrato que manda: «Contrato de assets de los íconos 3D» y bloque L4 de `LOTES-OLA-1.md` (`origin/claude/marketplace-ola1-plan`).
- Peldaño de evidencia: **TESTED** para los assets (bucle `identify` del DoD + test Flutter que resuelve las 14 claves en 1x/2x/3x desde el bundle real del paquete). No `VERIFIED` en app: ningún widget los consume todavía (eso es L3/H1.S5.M1).
- Trabajo anterior de la rama (render original, revisión de las formas): [evidencia/anterior-REPORTE.md](./evidencia/anterior-REPORTE.md).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| L4F.M1 | `modelar.py`/`exportar.py`/`generar.sh` usan las 14 `icono_clave` del contrato | `python3` (ast) compara `ICONOS` con la lista del contrato | PASS · `iguales True` |
| L4F.M2 | 14 maestros 1080×1080 RGBA en `herramientas/iconos-3d/maestros/<clave>.png`, contenido intacto | `identify` + `sha256sum` antes/después | PASS · `evidencia/identify.txt` (14 × `1080x1080 srgba`; sha256 idénticos 14/14) |
| L4F.M3 | 42 WebP regenerados desde el maestro en la ruta del contrato | bucle `identify` del bloque L4 | PASS · `evidencia/identify.txt`: 42 `PASS`, `FAIL: 0`; el más pesado `3.0x/almacen.webp` 15 638 B (tope 61 440) |
| L4F.M4 | `assets/categorias/` contiene solo los 42 WebP (sin `<codigo>/`, `fuente/` ni `LICENCIA.md`); procedencia en `herramientas/iconos-3d/PROCEDENCIA.md` | `find packages/diseno_flutter/assets/categorias -type f \| wc -l` | PASS · `42` |
| L4F.M5 | `pubspec.yaml` declara una sola entrada `- assets/categorias/` | `flutter test test/unidad test/widget test/goldens test/a11y` | PASS · `evidencia/flutter-test-suites-ci.txt` (`+231: All tests passed!`, exit 0). DoD corregido, ver «Desvíos» |
| L4F.M6 | Flutter resuelve `AssetImage('assets/categorias/<clave>.webp', package: 'aportaya_diseno')` a 96/192/288 px para las 14 claves, ≤ 60 KB, y el manifiesto tiene 14 entradas `.webp` con variantes {1x, 2x, 3x} | `flutter test test/assets_categorias_test.dart` (paquete temporal, fuente en `verificar_assets_test.dart.txt`) | PASS · `evidencia/flutter-test-assets.txt` (`+43: All tests passed!`) |
| L4F.M7 | Hojas de contacto claro/oscuro regeneradas desde los maestros y miradas, más una tira de los WebP 1x reales sobre los dos fondos | inspección (abajo) | PASS · PNG en `evidencia/hoja-{claro,oscuro}.png` (ignorados por `.gitignore`, no se versionan) |

## A medias
### L4F.M8 — Push, CI de #614 y comentario
- Qué anda: commits empujados sin force a `claude/mkt-iconos-3d`; comentario final en #614 con SHAs y evidencia.
- Qué no anda: el job `Detectar impacto del cambio` falla en `bash scripts/ci/sin_capturas.sh`. Reproducido local: «el cambio agrega 56 captura(s)», exit 1 (`evidencia/sin-capturas.txt`). Son los 42 WebP del contrato y los 14 maestros que el contrato pide en `herramientas/iconos-3d/`. El resto de los jobs depende de ese y queda en *skipped*.
- Qué falta exactamente: que el dueño del guard sume a `ALLOWLIST` de `scripts/ci/sin_capturas.sh` `|^packages/diseno_flutter/assets/categorias/|^herramientas/iconos-3d/maestros/` (o, si no se quieren maestros en git, solo la primera y sacar `maestros/` del repo: se regeneran con Blender). L4 no puede tocar `scripts/ci/` (regla de reparto de LOTES-OLA-1).
- Dónde quedó: rama `claude/mkt-iconos-3d`, compila, suites de la CI de `diseno_flutter` en verde en local.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| — | ninguna | — |

## Evidencia
- `evidencia/identify.txt` — bucle `identify` literal del DoD (42 líneas), chequeo de lado y tope por archivo, `find` = 42, `identify` de los 14 maestros.
- `evidencia/regenerar-desde-maestros.log` — `generar.sh --desde-maestros`, exit 0.
- `evidencia/flutter-test.txt` — `flutter test` completo del paquete: `00:42 +231 -16: Some tests failed.`; los 16 son de `test/capturas/catalogo_capturas_test.dart`.
- `evidencia/flutter-test-capturas-linea-base.txt` — los mismos 16 rojos en un worktree de `origin/dev` @ `ee240a5be`, sin el cambio de L4: `00:07 +0 -16`.
- `evidencia/flutter-test-suites-ci.txt` — `test/unidad test/widget test/goldens test/a11y`: `+231: All tests passed!`.
- `evidencia/flutter-test-assets.txt` — resolución de las 14 claves × 3 densidades + manifiesto: `+43: All tests passed!`.
- `evidencia/sin-capturas.txt` — el guard en local, exit 1, 56 archivos.
- `evidencia/anterior-*` — plan, reporte, log de render e identify del trabajo anterior de esta rama (movidos desde `evidencia/l4-*`).

```text
$ for c in almacen ... servicios; do for d in "" 2.0x/ 3.0x/; do identify -format "%f %wx%h %b\n" packages/diseno_flutter/assets/categorias/${d}$c.webp; done; done
almacen.webp 96x96 4078B
almacen.webp 192x192 9444B
almacen.webp 288x288 15638B
tecnologia.webp 96x96 2806B
... (42 líneas, todas 96/192/288, ver identify.txt)
FAIL: 0
```

### Revisión de las hojas (miradas)
- Los 14 con la clave nueva debajo, en el orden de la semilla (10 → 140). Misma cámara, luz, material y margen; la familia se lee igual que en el render original (las formas no cambiaron: los maestros son byte a byte los mismos).
- Tira de los WebP 1x reales (96 px) sobre `crema` y sobre `#07130D`: bordes de alfa limpios, sin halo blanco ni negro, sombra de contacto suave en claro; en oscuro la sombra casi no se ve, lo que no molesta.
- A 40 px se siguen reconociendo los 14; los más flojos siguen siendo `tecnologia` (teléfono angosto; en oscuro el cuerpo `ink` se funde y la silueta la da la pantalla), `belleza_cuidado` (piezas finas) y la pesa de `deportes`. `servicios` (engranaje + tilde) sigue abierto como decisión de Pablo.

## No cubierto
- El carrusel real en la app (3 viewports × 2 temas): es de L3 (H1.S5.M1).
- Re-render con Blender: no hay Blender en este contenedor; los WebP se derivaron del maestro (lo pedido). El camino `generar.sh` con Blender solo se revisó por lectura y por `ast` (claves); no se ejecutó en esta sesión.
- La CI de #614 más allá del job de impacto: el resto queda *skipped* mientras el guard falle.

## Desvíos del plan
- L4F.M5: el DoD decía `flutter test` → `All tests passed!`. El `flutter test` completo no puede dar verde en ningún clon: `test/capturas` compara contra PNG que el `.gitignore` excluye («NO son goldens de comparación», se generan con `--update-goldens`). Se corrigió el DoD a las suites que corre la CI más la línea base en `origin/dev` que demuestra que los 16 rojos son preexistentes y ajenos. No se generaron esas capturas para forzar el verde.
- Para correr Flutter se instaló Flutter 3.44.8 (la versión fijada en `ci.yml`) en `/opt/flutter` y se generó `lib/tokens/tokens.dart` como hace el script `build` del paquete (archivo ignorado por git).
- Los `docs/trabajo/2026-12-05-marketplace-socios/evidencia/l4-*` que había agregado esta misma rama se movieron a `L4/evidencia/anterior-*`: la carpeta `evidencia/` compartida vuelve al estado de la base. No se tocó ningún archivo preexistente fuera de la lista L4.

## Riesgos residuales
- 14 maestros PNG (~11 MB) versionados sin LFS; si el guard no los admite, la alternativa es sacarlos del repo y depender de Blender para regenerar.
- `blocker_gate.py` puede seguir marcando `H9.S1.M5 [BLOQUEADO]` de otro trabajo (`2026-12-04-corr-b-alta`): fuera del alcance.

## Decisiones y ambigüedades
- A1 (lista de 14 categorías): PROPUESTA hasta el OK de **Pablo**; se usaron las claves del contrato tal cual.
- Allowlist de `sin_capturas.sh` para los assets de producto y los maestros: decide **Pablo** (dueño del guard).
- Metáfora de `servicios`: decide **Pablo**.
- `pubspec.yaml` declara solo `- assets/categorias/`: Flutter toma las variantes de `2.0x/` y `3.0x/` sin declararlas (lo demuestra el test del manifiesto: variantes {1x, 2x, 3x} para las 14).
