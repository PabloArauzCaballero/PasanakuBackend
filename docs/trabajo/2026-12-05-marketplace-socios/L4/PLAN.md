# Plan — L4-fix · Íconos 3D al «Contrato de assets» (H1.S1.M4)

- Fecha: 2026-12-05 · Repo: PasanakuBackend · Rama: `claude/mkt-iconos-3d` (PR #614, sin merge) · Predecesor: commits `91307c95a`, `a5e958137`, `40dd7e555` de la misma rama
- Fuente que manda: «Contrato de assets de los íconos 3D» y bloque L4 de `docs/trabajo/2026-12-05-marketplace-socios/LOTES-OLA-1.md` en `origin/claude/marketplace-ola1-plan`.
- Resultado observable: L3 carga `AssetImage('assets/categorias/<icono_clave>.webp', package: 'aportaya_diseno')` con las 14 claves de la semilla y Flutter resuelve 1x/2x/3x solo.
- Kill-test: el bucle `identify` del bloque L4 falla en alguna de las 42 rutas, o `flutter test` del paquete se pone rojo.

## Alcance
- IN (lista «archivos L4»): `packages/diseno_flutter/assets/categorias/`, `packages/diseno_flutter/pubspec.yaml`, `herramientas/iconos-3d/`, `docs/trabajo/2026-12-05-marketplace-socios/L4/`.
- Desvío declarado: los `docs/trabajo/2026-12-05-marketplace-socios/evidencia/l4-*` que agregó esta misma rama se **mueven** a `L4/` (la carpeta `evidencia/` compartida vuelve al estado de la base; no se toca ningún archivo preexistente de ella).
- OUT: `scripts/ci/sin_capturas.sh` (su allowlist), la semilla, el carrusel (L3), el `PLAN.md` padre.
- Ambigüedades: A1 (lista de categorías, PROPUESTA hasta el OK de Pablo) sigue abierta; el contrato fija las 14 claves y se usan tal cual.

## H1 — Íconos según contrato
**CA:** Dado el paquete `aportaya_diseno`, cuando se pide `assets/categorias/<icono_clave>.webp` para cualquiera de las 14 claves, entonces existe en 96, 192 (2.0x/) y 288 (3.0x/) px, ≤ 60 KB, y el maestro ≥ 1080 vive fuera del bundle con su procedencia.
**DoD:** bucle `identify` del bloque L4 + `flutter test` del paquete, salidas en `L4/evidencia/`.
**Estado:** A MEDIAS — DoD del contrato en verde; CI de #614 roja por `sin_capturas.sh` (decisión de Pablo, ver REPORTE)

### H1.S1 — Script y regeneración
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| L4F.M1 | Claves de `modelar.py`/`generar.sh`/`exportar.py` = las 14 `icono_clave` | `python3` lista `ICONOS` = 14 claves del contrato | `python3 -c` de comparación → `iguales True` | HECHO |
| L4F.M2 | Maestros 1080 movidos a `herramientas/iconos-3d/maestros/<clave>.png` | 14 PNG 1080×1080 con alfa, contenido idéntico al anterior | `identify` + `sha256sum` antes/después | HECHO |
| L4F.M3 | `exportar.py --desde-maestros` regenera 42 WebP 96/192/288 en la ruta del contrato | bucle `identify` del bloque L4: 42 líneas, tamaños exactos, cada una ≤ 61 440 B | bucle → `L4/evidencia/identify.txt` | HECHO |
| L4F.M4 | Viejas carpetas `<codigo>/` y `LICENCIA.md` fuera del bundle; `PROCEDENCIA.md` en `herramientas/iconos-3d/` | `find assets/categorias -type f` = 42 WebP y nada más | `find … | wc -l` → 42 | HECHO |
| L4F.M5 | `pubspec.yaml` declara `- assets/categorias/` | una sola entrada; `flutter test` verde | `flutter pub get && flutter test` → `All tests passed!` | HECHO con DoD corregido: suites de la CI `test/unidad test/widget test/goldens test/a11y` 231/231 verde; `flutter test` completo deja 16 rojos PREEXISTENTES en `test/capturas` (idénticos en `origin/dev`, ver REPORTE) |
| L4F.M6 | Test de widget que resuelve las 14 claves desde el bundle (1x/2x/3x) | test en verde | `flutter test test/assets_categorias_test.dart` | HECHO |
| L4F.M7 | Hojas de contacto claro/oscuro regeneradas y miradas | dos PNG nuevos inspeccionados y descritos | `identify` + revisión escrita en REPORTE | HECHO |
| L4F.M8 | Commits, push sin force, CI de #614 revisada, comentario final | push OK, CI leída y clasificada | `gh api …/commits/<sha>/check-runs` | A MEDIAS — ver REPORTE |

Nota L4F.M6: `packages/diseno_flutter/test/` no está en la lista L4: el test corre en un paquete temporal que depende de `aportaya_diseno` por path; su fuente queda en `L4/verificar_assets_test.dart.txt`.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| `sin_capturas.sh` sigue rojo (WebP y maestros son `.png/.webp` fuera de su allowlist) | CI de #614 en rojo | Es política del guard, fuera de la lista L4: se registra con el cambio exacto de allowlist y decide Pablo |
| Sin Blender en el contenedor | no se re-renderiza | se regenera desde el maestro 1080 (que es lo que pide la orden) |
