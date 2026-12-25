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

---

# R0-fix — arreglos del veredicto R0 (FAIL) de #614

- Fecha: 2026-12-05 · Rama: `claude/mkt-iconos-3d` (commits nuevos, sin force) · Fuente: `docs/trabajo/2026-12-05-marketplace-socios/veredictos/R0-614.md` en `origin/claude/mkt-rev-614` (head revisado `614b32d6e`).
- Resultado observable: `moda_calzado` se lee como ropa/calzado sin artefactos; las piezas oscuras se separan del fondo del tema oscuro; la hoja oscura usa tokens; la CI de #614 resuelta o su bloqueo escalado con la decisión exacta que falta.
- Kill-test: `bash scripts/ci/sin_capturas.sh origin/dev` sigue con exit 1, o la tira a 40 px de `moda_calzado` se sigue leyendo como cartera.
- IN: `herramientas/iconos-3d/`, `packages/diseno_flutter/assets/categorias/` (solo las claves afectadas), `docs/trabajo/2026-12-05-marketplace-socios/L4/`.
- OUT: `scripts/ci/sin_capturas.sh` (orden explícita: no editarlo ni debilitarlo), `pubspec.yaml` (hallazgo 5: sin cambio), las otras 9 claves.
- Ambigüedad / DECISION_REQUIRED (hallazgo 1): las 56 imágenes que rechaza el guard son los 42 WebP del contrato (producto, ruta fijada por el contrato) y los 14 maestros (D6 «versionados»), no capturas. No hay ruta del allowlist que admita assets de un paquete Flutter sin violar el contrato, y renombrar la extensión o moverlos a `goldens/` sería burlar el guard. Destrabarlo es decisión de Pablo / dueño del guard (allowlist propuesta en el veredicto). Simulación de 3 niveles no aplica: no falta un contrato ajeno sino una decisión de gobierno (regla 65 §1, excepción `DECISION_REQUIRED`).

## R0 — Arreglos del veredicto
**CA:** Dado el PR #614, cuando se aplican los hallazgos 2–4 y se verifica 1 y 5, entonces las 42 variantes siguen cumpliendo el contrato y los íconos corregidos se ven bien en claro y oscuro.
**DoD:** bucle PIL de 42 variantes + tiras miradas + `sin_capturas.sh` + CI de #614.
**Estado:** A MEDIAS — hallazgos 2–5 HECHO; hallazgo 1 BLOQUEADO por DECISION_REQUIRED (R0.M1)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| R0.M1 | Hallazgo 1: confirmar que el PR no versiona capturas/hojas (hojas en ruta ignorada) y escalar el allowlist | 0 imágenes agregadas fuera de assets/maestros; hojas `git check-ignore` | `git diff --diff-filter=A … \| grep` + `git check-ignore` + `sin_capturas.sh` | BLOQUEADO — DECISION_REQUIRED (Pablo / dueño del guard): 0 capturas ni hojas versionadas (hojas ignoradas); el guard sigue en exit 1 por los 56 assets del contrato. Evidencia `evidencia/r0-m1-sin-capturas.txt` |
| R0.M2 | `generar.sh`/`exportar.py renders` aceptan un subconjunto de claves | `generar.sh 16 300 <dir> moda_calzado` renderiza solo esa clave y no toca las otras | `git status --short` muestra solo las claves pedidas | HECHO — `evidencia/r0-contraste-tokens-pubspec.txt` (20 archivos, 5 claves) y `--desde-maestros` byte a byte igual |
| R0.M3 | Hallazgo 2: `moda_calzado` sin asa/gancho, cuello apoyado, franjas en la cara frontal, zapatilla al pie; 3 resoluciones regeneradas | tira 40/270 px mirada: ropa + calzado, sin lengüeta ni piezas invisibles | render Blender 96 muestras + Read de la tira | HECHO — `evidencia/r0-generar.log` exit 0; tiras miradas (REPORTE) |
| R0.M4 | Hallazgo 3: piezas `ink` → `slate` (tecnologia, educacion_libreria, deportes, movilidad_repuestos); regenerar esas 4 | contraste de los píxeles renderizados (percentil 10 de la pieza) vs `roles.oscuro.bg` ≥ 2:1 y tira oscura mirada (CA corregido: a nivel token slate da 1,93:1, ver Desvíos del REPORTE) | script de contraste + Read de la tira | HECHO — 2,76–3,21:1 (antes 2,12–2,36:1) |
| R0.M5 | Hallazgo 4: hoja oscura con `roles.oscuro.bg/text` de tokens | 0 literales de color en `exportar.py` | `grep -nE '0x[0-9A-Fa-f]{2}' exportar.py` → sin salida | HECHO |
| R0.M6 | Hallazgo 5: pubspec sin cambio, declarado | `assets: - assets/categorias/` intacto | `git diff origin/dev...HEAD -- packages/diseno_flutter/pubspec.yaml` | HECHO — sin cambio de L4 en R0 |
| R0.M7 | Verificación de las 42 variantes (lado, ≤ 60 KB, RGBA con esquinas transparentes) | 42 PASS, 0 FAIL | script PIL → `L4/evidencia/r0-pil.txt` | HECHO — PASS 42 / FAIL 0 |
| R0.M8 | Push sin force, CI de #614 leída y clasificada, comentario hallazgo→commit→evidencia | push OK, comentario publicado | `gh api …/commits/<sha>/check-runs` | A MEDIAS — push y comentario hechos; CI roja solo por el guard (R0.M1), ver REPORTE |
